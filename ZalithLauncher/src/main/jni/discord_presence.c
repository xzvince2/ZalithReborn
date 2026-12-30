// Direct Rich Presence: talks to the installed Discord app, no account linking
#include <jni.h>
#include <string.h>
#include <stdbool.h>
#include <android/log.h>
#include "cdiscord.h"

#define APPLICATION_ID 1587686668062953514ULL

static Discord_Client client;
static bool ready;

static Discord_String wrap(const char *text) {
    Discord_String value = {(uint8_t *) text, strlen(text)};
    return value;
}

static void on_updated(Discord_ClientResult *result, void *data) {
    __android_log_print(ANDROID_LOG_INFO, "DiscordPresence", "update %s",
                        Discord_ClientResult_Successful(result) ? "ok" : "failed");
    Discord_ClientResult_Drop(result);
}

JNIEXPORT void JNICALL
Java_com_xvince_zenith_feature_discord_DiscordPresence_nativeUpdate(JNIEnv *env, jclass clazz,
        jstring details, jstring state, jlong start) {
    if (!ready) {
        Discord_Client_Init(&client);
        Discord_Client_SetApplicationId(&client, APPLICATION_ID);
        ready = true;
    }
    const char *details_chars = (*env)->GetStringUTFChars(env, details, NULL);
    const char *state_chars = (*env)->GetStringUTFChars(env, state, NULL);
    Discord_String details_value = wrap(details_chars);
    Discord_String state_value = wrap(state_chars);

    Discord_ActivityTimestamps timestamps;
    Discord_ActivityTimestamps_Init(&timestamps);
    Discord_ActivityTimestamps_SetStart(&timestamps, (uint64_t) start);

    Discord_Activity activity;
    Discord_Activity_Init(&activity);
    Discord_Activity_SetType(&activity, Discord_ActivityTypes_Playing);
    Discord_Activity_SetName(&activity, wrap("Zenith Launcher"));
    Discord_Activity_SetDetails(&activity, &details_value);
    Discord_Activity_SetState(&activity, &state_value);
    Discord_Activity_SetTimestamps(&activity, &timestamps);
    Discord_Client_UpdateRichPresence(&client, &activity, on_updated, NULL, NULL);

    Discord_Activity_Drop(&activity);
    Discord_ActivityTimestamps_Drop(&timestamps);
    (*env)->ReleaseStringUTFChars(env, details, details_chars);
    (*env)->ReleaseStringUTFChars(env, state, state_chars);
}

JNIEXPORT void JNICALL
Java_com_xvince_zenith_feature_discord_DiscordPresence_nativeTick(JNIEnv *env, jclass clazz) {
    Discord_RunCallbacks();
}
