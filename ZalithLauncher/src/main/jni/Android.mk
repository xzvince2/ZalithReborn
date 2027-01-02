LOCAL_PATH := $(call my-dir)
HERE_PATH := $(LOCAL_PATH)

# include $(HERE_PATH)/crash_dump/libbase/Android.mk
# include $(HERE_PATH)/crash_dump/libbacktrace/Android.mk
# include $(HERE_PATH)/crash_dump/debuggerd/Android.mk


LOCAL_PATH := $(HERE_PATH)

$(call import-module,prefab/bytehook)
LOCAL_PATH := $(HERE_PATH)


include $(CLEAR_VARS)
LOCAL_LDLIBS := -ldl -llog -landroid
LOCAL_MODULE := pojavexec
LOCAL_SHARED_LIBRARIES := driver_helper
LOCAL_CFLAGS += -rdynamic
LOCAL_C_INCLUDES := $(HERE_PATH) $(HERE_PATH)/../../../../bloodframe/android
LOCAL_SRC_FILES := \
    framegen.c \
    bigcoreaffinity.c \
    egl_bridge.c \
    ctxbridges/br_loader.c \
    ctxbridges/gl_bridge.c \
    ctxbridges/osm_bridge.c \
    ctxbridges/egl_loader.c \
    ctxbridges/osmesa_loader.c \
    ctxbridges/swap_interval_no_egl.c \
    ctxbridges/virgl_bridge.c \
    environ/environ.c \
    input_bridge_v3.c \
    jre_launcher.c \
    utils.c \
    stdio_is.c \
    java_exec_hooks.c \
    lwjgl_dlopen_hook.c

ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -DADRENO_POSSIBLE
LOCAL_LDLIBS += -lEGL -lGLESv2
endif
include $(BUILD_SHARED_LIBRARY)


include $(CLEAR_VARS)
LOCAL_MODULE := exithook
LOCAL_LDLIBS := -ldl -llog
LOCAL_SHARED_LIBRARIES := bytehook pojavexec
LOCAL_SRC_FILES := exit_hook.c
include $(BUILD_SHARED_LIBRARY)


include $(CLEAR_VARS)
LOCAL_LDLIBS := -ldl -llog -landroid
LOCAL_MODULE := driver_helper
LOCAL_SRC_FILES := \
    driver_helper/driver_helper.c \
    driver_helper/nsbypass.c
LOCAL_CFLAGS += -g -rdynamic

ifeq ($(TARGET_ARCH_ABI),arm64-v8a)
LOCAL_CFLAGS += -DADRENO_POSSIBLE
LOCAL_LDLIBS += -lEGL -lGLESv2
endif
include $(BUILD_SHARED_LIBRARY)


include $(CLEAR_VARS)
LOCAL_MODULE := linkerhook
LOCAL_SRC_FILES := \
    linkerhook/linkerhook.cpp \
    linkerhook/linkerns.c
LOCAL_LDFLAGS := -z global
include $(BUILD_SHARED_LIBRARY)


include $(CLEAR_VARS)
LOCAL_MODULE := pojavexec_awt
LOCAL_SRC_FILES := \
    awt_bridge.c
include $(BUILD_SHARED_LIBRARY)


include $(CLEAR_VARS)
LOCAL_MODULE := awt_headless
include $(BUILD_SHARED_LIBRARY)


LOCAL_PATH := $(HERE_PATH)/awt_xawt
include $(CLEAR_VARS)
LOCAL_MODULE := awt_xawt
LOCAL_EXPORT_C_INCLUDES := $(LOCAL_PATH)
LOCAL_SHARED_LIBRARIES := awt_headless
LOCAL_SRC_FILES := xawt_fake.c
include $(BUILD_SHARED_LIBRARY)


# delete fake libs after linked
$(info $(shell (rm $(HERE_PATH)/../jniLibs/*/libawt_headless.so)))



LOCAL_PATH := $(HERE_PATH)
include $(CLEAR_VARS)
LOCAL_MODULE := audiotap
LOCAL_LDLIBS := -llog -lOpenSLES
LOCAL_SRC_FILES := audio_tap.c
include $(BUILD_SHARED_LIBRARY)

ifeq ($(HAS_DISCORD),1)
LOCAL_PATH := $(HERE_PATH)
include $(CLEAR_VARS)
LOCAL_MODULE := discord_partner_sdk
LOCAL_SRC_FILES := discord/libs/$(TARGET_ARCH_ABI)/libdiscord_partner_sdk.so
LOCAL_EXPORT_C_INCLUDES := $(HERE_PATH)/discord/include
include $(PREBUILT_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := discord_presence
LOCAL_SHARED_LIBRARIES := discord_partner_sdk
LOCAL_LDLIBS := -llog
LOCAL_SRC_FILES := discord_presence.c
include $(BUILD_SHARED_LIBRARY)
endif

# Distant Horizons bundles a glibc build of its relocated zstd-jni, which cannot load on Android.
# This is zstd-jni 1.6.0-1 (BSD, see zstd_dh/LICENSE) with the JNI names relocated to match,
# found through java.library.path before DH unpacks its own copy.
include $(CLEAR_VARS)
LOCAL_PATH := $(HERE_PATH)/zstd_dh
LOCAL_MODULE := zstd-jni_dh-1.6.0-1
LOCAL_C_INCLUDES := $(LOCAL_PATH) $(LOCAL_PATH)/common
LOCAL_SRC_FILES := $(patsubst $(LOCAL_PATH)/%,%,$(wildcard $(LOCAL_PATH)/*.c $(LOCAL_PATH)/common/*.c \
    $(LOCAL_PATH)/compress/*.c $(LOCAL_PATH)/decompress/*.c $(LOCAL_PATH)/dictBuilder/*.c))
LOCAL_CFLAGS := -O3 -DZSTD_MULTITHREAD=1 -DZSTD_DISABLE_ASM=1
include $(BUILD_SHARED_LIBRARY)
LOCAL_PATH := $(HERE_PATH)

# Distant Horizons also ships its relocated sqlite-jdbc without any Android library.
# sqlite-jdbc's NativeDB.c (Apache 2.0, names relocated) with the public domain SQLite amalgamation.
include $(CLEAR_VARS)
LOCAL_PATH := $(HERE_PATH)/sqlite_dh
LOCAL_MODULE := sqlitejdbc
LOCAL_C_INCLUDES := $(LOCAL_PATH)
LOCAL_SRC_FILES := sqlite3.c NativeDB.c
LOCAL_CFLAGS := -O2 -DSQLITE_ENABLE_LOAD_EXTENSION=1 -DHAVE_USLEEP=1 -DSQLITE_ENABLE_COLUMN_METADATA \
    -DSQLITE_CORE -DSQLITE_ENABLE_FTS3 -DSQLITE_ENABLE_FTS3_PARENTHESIS -DSQLITE_ENABLE_FTS5 \
    -DSQLITE_ENABLE_RTREE -DSQLITE_ENABLE_MATH_FUNCTIONS -DSQLITE_THREADSAFE=1 -DSQLITE_DEFAULT_MEMSTATUS=0
LOCAL_LDLIBS := -ldl -lm -llog
include $(BUILD_SHARED_LIBRARY)
LOCAL_PATH := $(HERE_PATH)
