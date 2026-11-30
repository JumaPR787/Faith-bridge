/*
 * Puente JNI entre com.faithbridge.v2.audio.dsp.RnNoise y RNNoise (BSD-3, Xiph/Mozilla).
 * Cada cuadro: 480 muestras float a 48 kHz en escala de short (±32768), procesado en sitio.
 */
#include <jni.h>
#include <stdint.h>
#include "rnnoise.h"

#define FB_FRAME_SIZE 480

JNIEXPORT jint JNICALL
Java_com_faithbridge_v2_audio_dsp_RnNoise_nativeFrameSize(JNIEnv *env, jclass clazz) {
    (void) env;
    (void) clazz;
    return (jint) rnnoise_get_frame_size();
}

JNIEXPORT jlong JNICALL
Java_com_faithbridge_v2_audio_dsp_RnNoise_nativeCreate(JNIEnv *env, jclass clazz) {
    (void) env;
    (void) clazz;
    DenoiseState *state = rnnoise_create(NULL);
    return (jlong) (intptr_t) state;
}

JNIEXPORT void JNICALL
Java_com_faithbridge_v2_audio_dsp_RnNoise_nativeDestroy(JNIEnv *env, jclass clazz, jlong handle) {
    (void) env;
    (void) clazz;
    if (handle != 0) {
        rnnoise_destroy((DenoiseState *) (intptr_t) handle);
    }
}

JNIEXPORT jfloat JNICALL
Java_com_faithbridge_v2_audio_dsp_RnNoise_nativeProcess(JNIEnv *env, jclass clazz, jlong handle,
                                                         jfloatArray in_out) {
    (void) clazz;
    if (handle == 0 || in_out == NULL) return 0.0f;
    if ((*env)->GetArrayLength(env, in_out) < FB_FRAME_SIZE) return 0.0f;

    float buffer[FB_FRAME_SIZE];
    (*env)->GetFloatArrayRegion(env, in_out, 0, FB_FRAME_SIZE, buffer);
    float vad = rnnoise_process_frame((DenoiseState *) (intptr_t) handle, buffer, buffer);
    (*env)->SetFloatArrayRegion(env, in_out, 0, FB_FRAME_SIZE, buffer);
    return (jfloat) vad;
}
