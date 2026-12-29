cmake_minimum_required(VERSION 3.22.1)
project(slate_tcc C)

set(TCC_DIR "${CMAKE_CURRENT_SOURCE_DIR}/tinycc")

add_library(slate_tcc SHARED
    tcc_jni.c
    ${TCC_DIR}/libtcc.c
)

target_include_directories(slate_tcc PRIVATE ${TCC_DIR})

# Redirect TinyCC's dlsym calls to slate_dlsym so Bionic libc/libm resolve inside Android's isolated app namespace
set_source_files_properties(${TCC_DIR}/libtcc.c PROPERTIES
    COMPILE_OPTIONS "-include;${CMAKE_CURRENT_SOURCE_DIR}/slate_dlsym.h"
)

target_compile_definitions(slate_tcc PRIVATE
    ONE_SOURCE=1
    TCC_TARGET_ARM64=1
    CONFIG_TCC_PREDEFS=1
    CONFIG_TCC_SEMLOCK=1
    CONFIG_TCC_BCHECK=0
    CONFIG_TCC_BACKTRACE=0
)

target_link_options(slate_tcc PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(slate_tcc dl m log)
