#include <dlfcn.h>
#include <errno.h>
#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#include "libtcc.h"

#define MAX_CAPTURE_BYTES (256 * 1024)

typedef struct {
    char *data;
    size_t len;
    size_t cap;
    int truncated;
} StrBuf;

typedef struct {
    int fd;
    StrBuf buf;
} PipeReader;

void *slate_dlsym(void *handle, const char *symbol) {
    void *p = dlsym(handle, symbol);
    if (p) return p;
    if (handle == RTLD_DEFAULT || handle == NULL) {
        static void *h_libc = NULL;
        static void *h_libm = NULL;
        if (!h_libc) h_libc = dlopen("libc.so", RTLD_NOW);
        if (!h_libm) h_libm = dlopen("libm.so", RTLD_NOW);
        if (h_libc) p = dlsym(h_libc, symbol);
        if (!p && h_libm) p = dlsym(h_libm, symbol);
    }
    return p;
}

static void buf_append(StrBuf *b, const char *src, size_t n) {
    if (n == 0 || b->truncated) return;
    if (b->len + n > MAX_CAPTURE_BYTES) {
        n = (b->len < MAX_CAPTURE_BYTES) ? (MAX_CAPTURE_BYTES - b->len) : 0;
        b->truncated = 1;
    }
    if (b->len + n + 1 > b->cap) {
        size_t next = b->cap ? b->cap * 2 : 1024;
        while (next < b->len + n + 1) next *= 2;
        char *p = (char *)realloc(b->data, next);
        if (!p) return;
        b->data = p;
        b->cap = next;
    }
    if (n > 0) {
        memcpy(b->data + b->len, src, n);
        b->len += n;
    }
    if (b->data) b->data[b->len] = '\0';
}

static void on_tcc_error(void *opaque, const char *msg) {
    StrBuf *err = (StrBuf *)opaque;
    buf_append(err, msg, strlen(msg));
    buf_append(err, "\n", 1);
}

static void *drain_pipe(void *arg) {
    PipeReader *r = (PipeReader *)arg;
    char tmp[1024];
    ssize_t n;
    while ((n = read(r->fd, tmp, sizeof(tmp))) > 0) {
        buf_append(&r->buf, tmp, (size_t)n);
    }
    close(r->fd);
    return NULL;
}

static jobjectArray make_result(JNIEnv *env, int exit_code, const char *out, const char *err) {
    jclass strCls = (*env)->FindClass(env, "java/lang/String");
    jobjectArray arr = (*env)->NewObjectArray(env, 3, strCls, NULL);
    char codeStr[32];
    snprintf(codeStr, sizeof(codeStr), "%d", exit_code);
    (*env)->SetObjectArrayElement(env, arr, 0, (*env)->NewStringUTF(env, codeStr));
    (*env)->SetObjectArrayElement(env, arr, 1, (*env)->NewStringUTF(env, out ? out : ""));
    (*env)->SetObjectArrayElement(env, arr, 2, (*env)->NewStringUTF(env, err ? err : ""));
    return arr;
}

static void append_escaped_filename(StrBuf *dst, const char *name) {
    buf_append(dst, "#line 1 \"", 9);
    for (const char *p = name; *p; ++p) {
        if (*p == '"' || *p == '\\') buf_append(dst, "\\", 1);
        if (*p != '\n' && *p != '\r') buf_append(dst, p, 1);
    }
    buf_append(dst, "\"\n", 2);
}

JNIEXPORT jobjectArray JNICALL
Java_dev_slate_runner_TccNative_compileAndRun(
    JNIEnv *env,
    jobject thiz,
    jstring jSource,
    jstring jFileName,
    jstring jSysrootDir
) {
    (void)thiz;

    const char *source = (*env)->GetStringUTFChars(env, jSource, NULL);
    const char *fileName = (*env)->GetStringUTFChars(env, jFileName, NULL);
    const char *sysroot = (*env)->GetStringUTFChars(env, jSysrootDir, NULL);

    StrBuf diag = {0};
    StrBuf wrapped = {0};
    append_escaped_filename(&wrapped, fileName ? fileName : "main.c");
    if (source) buf_append(&wrapped, source, strlen(source));

    TCCState *s = tcc_new();
    if (!s) {
        (*env)->ReleaseStringUTFChars(env, jSource, source);
        (*env)->ReleaseStringUTFChars(env, jFileName, fileName);
        (*env)->ReleaseStringUTFChars(env, jSysrootDir, sysroot);
        free(wrapped.data);
        return make_result(env, 1, "", "Failed to initialize TinyCC.");
    }

    tcc_set_error_func(s, &diag, on_tcc_error);
    // shortcut: -nostdlib skips libtcc1.a; bundle arm64 libtcc1.a later if 128-bit long double helpers are needed
    tcc_set_options(s, "-nostdlib -Wall");
    tcc_set_output_type(s, TCC_OUTPUT_MEMORY);

    char pathBuf[1024];
    snprintf(pathBuf, sizeof(pathBuf), "%s/tcc-include", sysroot);
    tcc_add_sysinclude_path(s, pathBuf);
    snprintf(pathBuf, sizeof(pathBuf), "%s/ndk-include/aarch64-linux-android", sysroot);
    tcc_add_sysinclude_path(s, pathBuf);
    snprintf(pathBuf, sizeof(pathBuf), "%s/ndk-include", sysroot);
    tcc_add_sysinclude_path(s, pathBuf);

    // Bionic's versioning.h already stubs availability macros for non-Clang compilers; only stub Clang nullability qualifiers
    tcc_define_symbol(s, "__ANDROID__", "1");
    tcc_define_symbol(s, "__ANDROID_API__", "29");
    tcc_define_symbol(s, "_Nonnull", "");
    tcc_define_symbol(s, "_Nullable", "");
    tcc_define_symbol(s, "_Null_unspecified", "");

    int exitCode = 1;
    PipeReader outReader = { .fd = -1, .buf = {0} };
    PipeReader errReader = { .fd = -1, .buf = {0} };

    size_t beforeCompile = diag.len;
    if (tcc_compile_string(s, wrapped.data ? wrapped.data : "") == -1) {
        if (diag.len == beforeCompile) {
            const char *msg = "tcc: error: compilation failed\n";
            buf_append(&diag, msg, strlen(msg));
        }
        goto done;
    }

    errno = 0;
    size_t beforeReloc = diag.len;
    if (tcc_relocate(s) < 0) {
        if (diag.len == beforeReloc) {
            char msg[192];
            snprintf(msg, sizeof(msg), "tcc: error: relocation failed (errno=%d: %s)\n", errno, strerror(errno));
            buf_append(&diag, msg, strlen(msg));
        }
        goto done;
    }

    typedef int (*MainFn)(int, char **);
    MainFn mainFn = (MainFn)tcc_get_symbol(s, "main");
    if (!mainFn) {
        const char *msg = "tcc: error: 'main' function not found\n";
        buf_append(&diag, msg, strlen(msg));
        goto done;
    }

    int outPipe[2], errPipe[2];
    if (pipe(outPipe) != 0 || pipe(errPipe) != 0) {
        const char *msg = "tcc: error: failed to create output pipes\n";
        buf_append(&diag, msg, strlen(msg));
        goto done;
    }

    fflush(stdout);
    fflush(stderr);
    int savedOut = dup(STDOUT_FILENO);
    int savedErr = dup(STDERR_FILENO);
    dup2(outPipe[1], STDOUT_FILENO);
    dup2(errPipe[1], STDERR_FILENO);
    close(outPipe[1]);
    close(errPipe[1]);
    setvbuf(stdout, NULL, _IONBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);

    outReader.fd = outPipe[0];
    errReader.fd = errPipe[0];
    pthread_t tOut, tErr;
    pthread_create(&tOut, NULL, drain_pipe, &outReader);
    pthread_create(&tErr, NULL, drain_pipe, &errReader);

    char *argv0 = strdup(fileName ? fileName : "main.c");
    char *argv[] = { argv0, NULL };
    exitCode = mainFn(1, argv);
    free(argv0);

    fflush(stdout);
    fflush(stderr);
    dup2(savedOut, STDOUT_FILENO);
    dup2(savedErr, STDERR_FILENO);
    close(savedOut);
    close(savedErr);

    pthread_join(tOut, NULL);
    pthread_join(tErr, NULL);

done:
    tcc_delete(s);
    if (errReader.buf.len > 0) {
        buf_append(&diag, errReader.buf.data, errReader.buf.len);
    }

    jobjectArray result = make_result(env, exitCode, outReader.buf.data, diag.data);

    free(wrapped.data);
    free(diag.data);
    free(outReader.buf.data);
    free(errReader.buf.data);
    (*env)->ReleaseStringUTFChars(env, jSource, source);
    (*env)->ReleaseStringUTFChars(env, jFileName, fileName);
    (*env)->ReleaseStringUTFChars(env, jSysrootDir, sysroot);
    return result;
}
