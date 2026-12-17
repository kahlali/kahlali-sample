/*
 * SPDX-License-Identifier: Apache-2.0 OR MIT
 * Copyright (C) 2026 Hsin-Hsien Lee
 */
/*
 * 建一個「帶執行緒數」的 XNNPACK delegate。
 *
 * 為什麼要有這支：LiteRT 1.4.2（Java，Maven com.google.ai.edge.litert:litert）預設套上的 XNNPACK delegate
 * 用的是 TfLiteXNNPackDelegateOptionsDefault()（num_threads＝0＝不建 thread pool），
 * Interpreter.Options.setNumThreads(n) 傳不到它（OpResolverLazyDelegateProxy::createXNNPackDelegate 沒用到
 * context 的 recommended_num_threads）——所以 CPU 推論永遠單核。Java API 也沒有 XNNPACK delegate 的類別可以自己建。
 * 這裡用 libtensorflowlite_jni.so 自己匯出的 C API（TfLiteXNNPackDelegateCreate）建一個 num_threads＝n 的，
 * 其餘選項跟預設那個完全一樣（先拿 OptionsDefault 再只改 num_threads）。Java 端當一般 Delegate 加進 Interpreter.Options，
 * 同時 setUseXNNPACK(false) 關掉預設那個。
 *
 * 不編譯期相依 LiteRT：dlopen 已載入的 libtensorflowlite_jni.so（RTLD_NOLOAD，呼叫前先 TensorFlowLite.init()）。
 * 找不到就回 0，Java 端退回原本的預設 XNNPACK（單核，但照樣能跑）。
 */
#include <dlfcn.h>
#include <jni.h>
#include <stdint.h>
#include <string.h>

#define FN(name) Java_com_coreedgelab_cel_diag_XnnpackNative_##name

/*
 * TfLiteXNNPackDelegateOptions 只用到第一個欄位 int32_t num_threads（tflite/delegates/xnnpack/xnnpack_delegate.h，
 * 從 TF 2.x 起一直是第一個）。整個 struct 不抄：OptionsDefault 寫進一塊夠大的緩衝區（1.4.2 實際 64 bytes），
 * 只改開頭 4 bytes，原樣交回 Create——跟 LiteRT 版本的 struct 長度脫鉤。
 * 回傳 struct by value 在 AArch64／x86-64 都是呼叫端給緩衝區（>16 bytes），宣告成較大的型別不影響。
 */
typedef struct { _Alignas(16) unsigned char bytes[512]; } XnnOptions;
typedef XnnOptions (*OptionsDefaultFn)(void);
typedef void* (*CreateFn)(const XnnOptions*);
typedef void (*DeleteFn)(void*);

static void* tflite(void) { return dlopen("libtensorflowlite_jni.so", RTLD_NOW | RTLD_NOLOAD); }

/* 回 TfLiteDelegate*（給 Delegate.getNativeHandle()）；建不起來回 0。threads ≤ 1 也照建（＝跟預設一樣單核）。 */
JNIEXPORT jlong JNICALL FN(create)(JNIEnv* e, jclass c, jint threads) {
    (void)e; (void)c;
    void* h = tflite();
    if (!h) return 0;
    OptionsDefaultFn def = (OptionsDefaultFn)dlsym(h, "TfLiteXNNPackDelegateOptionsDefault");
    CreateFn create = (CreateFn)dlsym(h, "TfLiteXNNPackDelegateCreate");
    if (!def || !create || !dlsym(h, "TfLiteXNNPackDelegateDelete")) return 0;
    XnnOptions o = def();
    int32_t n = threads > 1 ? (int32_t)threads : 0;   /* 0／1＝不建 thread pool（XNNPACK 的約定） */
    memcpy(o.bytes, &n, sizeof n);
    return (jlong)(intptr_t)create(&o);
    /* 不 dlclose：NOLOAD 拿到的是 LiteRT 自己載入的那份，關掉只是減參考數 */
}

JNIEXPORT void JNICALL FN(delete)(JNIEnv* e, jclass c, jlong handle) {
    (void)e; (void)c;
    if (!handle) return;
    void* h = tflite();
    DeleteFn del = h ? (DeleteFn)dlsym(h, "TfLiteXNNPackDelegateDelete") : NULL;
    if (del) del((void*)(intptr_t)handle);
}
