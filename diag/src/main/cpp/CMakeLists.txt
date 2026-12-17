# SPDX-License-Identifier: Apache-2.0 OR MIT
cmake_minimum_required(VERSION 3.22)
project(celdiag C)
add_library(celdiag SHARED nnapi_jni.c xnnpack_jni.c)   # NNAPI 裝置列舉、帶執行緒數的 XNNPACK delegate
target_compile_options(celdiag PRIVATE -Wall -Wextra -Werror)
target_link_libraries(celdiag log dl)
# Android 15+ 16 KB 分頁裝置
target_link_options(celdiag PRIVATE "-Wl,-z,max-page-size=16384")
