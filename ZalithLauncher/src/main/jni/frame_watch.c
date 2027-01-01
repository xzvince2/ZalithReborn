// Temporary diagnostics for the 26.2 gray screen: if nothing was presented 30 seconds after the
// first context, print the game's screen state and what its threads are doing
#include <jni.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <environ/environ.h>
#include "frame_watch.h"

static atomic_bool swapped, started;

static bool failed(JNIEnv *env, const char *what) {
    if (!(*env)->ExceptionCheck(env)) return false;
    printf("FrameWatch: failed at %s\n", what);
    (*env)->ExceptionDescribe(env);
    (*env)->ExceptionClear(env);
    return true;
}

static jobject call(JNIEnv *env, jobject object, const char *name, const char *signature) {
    jclass clazz = (*env)->GetObjectClass(env, object);
    return (*env)->CallObjectMethod(env, object, (*env)->GetMethodID(env, clazz, name, signature));
}

static void print_string(JNIEnv *env, const char *format, jobject object) {
    jstring string = call(env, object, "toString", "()Ljava/lang/String;");
    if (failed(env, "toString") || string == NULL) return;
    const char *chars = (*env)->GetStringUTFChars(env, string, NULL);
    printf(format, chars);
    (*env)->ReleaseStringUTFChars(env, string, chars);
    (*env)->DeleteLocalRef(env, string);
}

static int flag(JNIEnv *env, jobject object, const char *name, const char *signature) {
    if (object == NULL) return -1;
    jfieldID field = (*env)->GetFieldID(env, (*env)->GetObjectClass(env, object), name, signature);
    if (failed(env, name)) return -1;
    return signature[0] == 'Z' ? (*env)->GetBooleanField(env, object, field)
                               : (*env)->GetIntField(env, object, field);
}

static jobject member(JNIEnv *env, jobject object, const char *name, const char *signature) {
    jfieldID field = (*env)->GetFieldID(env, (*env)->GetObjectClass(env, object), name, signature);
    if (failed(env, name)) return NULL;
    return (*env)->GetObjectField(env, object, field);
}

static void print_game_state(JNIEnv *env, jobject loader) {
    jstring name = (*env)->NewStringUTF(env, "net.minecraft.client.Minecraft");
    jclass loaderClass = (*env)->FindClass(env, "java/lang/ClassLoader");
    jclass minecraft = (*env)->CallObjectMethod(env, loader, (*env)->GetMethodID(env, loaderClass,
            "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;"), name);
    if (failed(env, "loadClass")) return;
    jfieldID instanceField = (*env)->GetStaticFieldID(env, minecraft, "instance", "Lnet/minecraft/client/Minecraft;");
    if (failed(env, "instance")) return;
    jobject game = (*env)->GetStaticObjectField(env, minecraft, instanceField);
    if (game == NULL) return;
    printf("FrameWatch: surfaceIsInvalid=%d needsReconfiguring=%d\n",
           flag(env, game, "surfaceIsInvalid", "Z"), flag(env, game, "windowSurfaceNeedsReconfiguring", "Z"));
    jobject window = member(env, game, "window", "Lcom/mojang/blaze3d/platform/Window;");
    printf("FrameWatch: minimized=%d framebuffer=%dx%d\n", flag(env, window, "minimized", "Z"),
           flag(env, window, "framebufferWidth", "I"), flag(env, window, "framebufferHeight", "I"));
    jobject surface = member(env, game, "windowSurface", "Lcom/mojang/blaze3d/systems/GpuSurface;");
    printf("FrameWatch: surface=%d acquired=%d\n", surface != NULL, flag(env, surface, "hasImageAcquired", "Z"));
}

static void *watch(void *unused) {
    sleep(30);
    if (atomic_load(&swapped)) return NULL;
    JavaVM *vm = pojav_environ->runtimeJavaVMPtr;
    JNIEnv *env = NULL;
    if (vm == NULL || (*vm)->AttachCurrentThreadAsDaemon(vm, (void **) &env, NULL) != JNI_OK) return NULL;
    printf("FrameWatch: no frame shown after 30 seconds\n");

    jclass threadClass = (*env)->FindClass(env, "java/lang/Thread");
    jobject traces = (*env)->CallStaticObjectMethod(env, threadClass,
            (*env)->GetStaticMethodID(env, threadClass, "getAllStackTraces", "()Ljava/util/Map;"));
    if (!failed(env, "getAllStackTraces")) {
        jobject entries = call(env, call(env, traces, "entrySet", "()Ljava/util/Set;"), "toArray", "()[Ljava/lang/Object;");
        for (int i = 0; i < (*env)->GetArrayLength(env, entries); i++) {
            (*env)->PushLocalFrame(env, 64);
            jobject entry = (*env)->GetObjectArrayElement(env, entries, i);
            jobject thread = call(env, entry, "getKey", "()Ljava/lang/Object;");
            jstring name = call(env, thread, "getName", "()Ljava/lang/String;");
            const char *chars = (*env)->GetStringUTFChars(env, name, NULL);
            bool wanted = !strcmp(chars, "Render thread") || !strcmp(chars, "main");
            if (wanted) printf("FrameWatch: thread %s\n", chars);
            (*env)->ReleaseStringUTFChars(env, name, chars);
            if (wanted) {
                print_string(env, "FrameWatch:   state %s\n", call(env, thread, "getState", "()Ljava/lang/Thread$State;"));
                jobjectArray frames = call(env, entry, "getValue", "()Ljava/lang/Object;");
                for (int j = 0; j < (*env)->GetArrayLength(env, frames) && j < 30; j++) {
                    jobject frame = (*env)->GetObjectArrayElement(env, frames, j);
                    print_string(env, "FrameWatch:   at %s\n", frame);
                    (*env)->DeleteLocalRef(env, frame);
                }
                jobject loader = call(env, thread, "getContextClassLoader", "()Ljava/lang/ClassLoader;");
                if (loader != NULL) print_game_state(env, loader);
            }
            (*env)->PopLocalFrame(env, NULL);
        }
    }
    printf("FrameWatch: done\n");
    fflush(stdout);
    (*vm)->DetachCurrentThread(vm);
    return NULL;
}

void frame_watch_start(void) {
    if (getenv("ZL_LWJGL341") == NULL || getenv("ZL_SDL") != NULL || atomic_exchange(&started, true)) return;
    printf("FrameWatch: watching for the first frame\n");
    pthread_t thread;
    if (pthread_create(&thread, NULL, watch, NULL) == 0) pthread_detach(thread);
}

void frame_watch_swapped(void) {
    atomic_store(&swapped, true);
}
