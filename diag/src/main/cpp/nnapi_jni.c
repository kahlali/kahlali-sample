/*
 * SPDX-License-Identifier: Apache-2.0 OR MIT
 * Copyright (C) 2026 Hsin-Hsien Lee
 */
/*
 * NNAPI 裝置列舉：dlopen libneuralnetworks（判斷有沒有真的加速器，而不是只有 nnapi-reference）。
 */
#include <dlfcn.h>
#include <jni.h>
#include <stdint.h>
#include <stdio.h>

#define FN(name) Java_com_coreedgelab_cel_diag_NnapiNative_##name

/* NNAPI 裝置："名稱|型別"（型別：2=CPU 3=GPU 4=ACCELERATOR 1=OTHER 0=UNKNOWN）。沒有 NNAPI 回空陣列。 */
typedef struct ANeuralNetworksDevice ANeuralNetworksDevice;
JNIEXPORT jobjectArray JNICALL FN(nnapiDevices)(JNIEnv* e, jclass c) {
    (void)c;
    jclass str = (*e)->FindClass(e, "java/lang/String");
    void* h = dlopen("libneuralnetworks.so", RTLD_NOW | RTLD_LOCAL);
    int (*count)(uint32_t*) = h ? (int (*)(uint32_t*))dlsym(h, "ANeuralNetworks_getDeviceCount") : NULL;
    int (*get)(uint32_t, ANeuralNetworksDevice**) = h ? (int (*)(uint32_t, ANeuralNetworksDevice**))dlsym(h, "ANeuralNetworks_getDevice") : NULL;
    int (*nameOf)(const ANeuralNetworksDevice*, const char**) = h ? (int (*)(const ANeuralNetworksDevice*, const char**))dlsym(h, "ANeuralNetworksDevice_getName") : NULL;
    int (*typeOf)(const ANeuralNetworksDevice*, int32_t*) = h ? (int (*)(const ANeuralNetworksDevice*, int32_t*))dlsym(h, "ANeuralNetworksDevice_getType") : NULL;
    uint32_t n = 0;
    if (!count || !get || !nameOf || !typeOf || count(&n) != 0) n = 0;
    jobjectArray out = (*e)->NewObjectArray(e, (jsize)n, str, NULL);
    for (uint32_t i = 0; i < n; i++) {
        ANeuralNetworksDevice* d = NULL;
        const char* nm = "?";
        int32_t ty = 0;
        if (get(i, &d) == 0 && d) { nameOf(d, &nm); typeOf(d, &ty); }
        char line[160];
        snprintf(line, sizeof line, "%s|%d", nm ? nm : "?", (int)ty);
        (*e)->SetObjectArrayElement(e, out, (jsize)i, (*e)->NewStringUTF(e, line));
    }
    /* 不 dlclose：libneuralnetworks 在 app 生命週期內通常已被 LiteRT 載入，關掉沒有好處 */
    return out;
}
