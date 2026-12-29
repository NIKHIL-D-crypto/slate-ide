#ifndef SLATE_DLSYM_H
#define SLATE_DLSYM_H

#include <dlfcn.h>

void *slate_dlsym(void *handle, const char *symbol);

#define dlsym(h, s) slate_dlsym((h), (s))

#endif
