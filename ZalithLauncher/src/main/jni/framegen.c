// Frame generation for OpenGL ES renderers, using libbloodframe.so and the user's Lossless.dll.
// Only system EGL/GLES entry points are used, and all GL state that is touched gets restored,
// so translation layers such as MobileGlues don't notice.
#define VK_NO_PROTOTYPES
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <GLES2/gl2ext.h>
#include <android/hardware_buffer.h>
#include <dlfcn.h>
#include <jni.h>
#include <poll.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <vulkan/vulkan.h>

#include "bb_lsfg.h"
#include "framegen.h"

// Generation cost grows with the size, so the shared images are limited to about 720p
#define MAX_PIXELS (1280 * 720)

#define GL_FUNCS(X) X(glGenTextures) X(glDeleteTextures) X(glBindTexture) X(glTexStorage2D) \
    X(glGenFramebuffers) X(glDeleteFramebuffers) X(glBindFramebuffer) X(glFramebufferTexture2D) \
    X(glCheckFramebufferStatus) X(glBlitFramebuffer) X(glGetIntegerv) X(glIsEnabled) X(glEnable) \
    X(glDisable) X(glReadBuffer) X(glFlush) X(glFinish) X(glGetError)
#define EGL_FUNCS(X) X(eglGetCurrentContext) X(eglGetCurrentDisplay) X(eglGetProcAddress) X(eglQuerySurface)
#define BB_FUNCS(X) X(bb_lsfg_init) X(bb_lsfg_create_context) X(bb_lsfg_present) X(bb_lsfg_destroy_context)

#define DECLARE(name) static __typeof__(&name) p_##name;
GL_FUNCS(DECLARE)
EGL_FUNCS(DECLARE)
BB_FUNCS(DECLARE)
static PFNEGLCREATESYNCKHRPROC p_createSync;
static PFNEGLDESTROYSYNCKHRPROC p_destroySync;
static PFNEGLWAITSYNCKHRPROC p_waitSync;
static PFNEGLDUPNATIVEFENCEFDANDROIDPROC p_dupFence;
static PFNEGLCREATEIMAGEKHRPROC p_createImage;
static PFNEGLDESTROYIMAGEKHRPROC p_destroyImage;
static PFNEGLGETNATIVECLIENTBUFFERANDROIDPROC p_clientBuffer;
static PFNEGLPRESENTATIONTIMEANDROIDPROC p_presentationTime;
static PFNGLEGLIMAGETARGETTEXTURE2DOESPROC p_imageTarget;

static int64_t now_ns(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000000000ll + t.tv_nsec;
}

static int state; // 0: not started, 1: running, -1: off for good
static EGLContext context;
static EGLDisplay display;
static BbLsfgInfo info;
static int lsfg = -1;
static int width, height, smallWidth, smallHeight;
// 0 and 1: inputs, 2: generated output (all shared), 3: full size copy of the real frame
static AHardwareBuffer *buffers[3];
static EGLImageKHR images[3];
static GLuint textures[4], framebuffers[4];
static uint64_t frame;
static int batchFd = -1;
static int64_t lastSwap, interval;
static volatile int generatedFps;
static int generatedCount;
static int64_t countedSince;

JNIEXPORT jint JNICALL
Java_org_lwjgl_glfw_CallbackBridge_getGeneratedFps(JNIEnv *env, jclass clazz) {
    // Stale after a second without frames
    return now_ns() - countedSince > 2000000000ll ? 0 : generatedFps;
}

#define LOG(...) do { printf("framegen: " __VA_ARGS__); printf("\n"); fflush(stdout); } while (0)

static bool query_gpu(PFN_vkGetInstanceProcAddr gipa, BbLsfgConfig *config) {
    PFN_vkCreateInstance createInstance = (PFN_vkCreateInstance) gipa(NULL, "vkCreateInstance");
    VkApplicationInfo app = {.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO, .apiVersion = VK_API_VERSION_1_1};
    VkInstanceCreateInfo create = {.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO, .pApplicationInfo = &app};
    VkInstance instance;
    if (!createInstance || createInstance(&create, NULL, &instance) != VK_SUCCESS) return false;
    PFN_vkDestroyInstance destroyInstance = (PFN_vkDestroyInstance) gipa(instance, "vkDestroyInstance");
    PFN_vkEnumeratePhysicalDevices enumerate =
            (PFN_vkEnumeratePhysicalDevices) gipa(instance, "vkEnumeratePhysicalDevices");
    PFN_vkGetPhysicalDeviceProperties2 properties =
            (PFN_vkGetPhysicalDeviceProperties2) gipa(instance, "vkGetPhysicalDeviceProperties2");
    uint32_t count = 1;
    VkPhysicalDevice device;
    bool found = properties && enumerate(instance, &count, &device) >= 0 && count > 0;
    if (found) {
        VkPhysicalDeviceIDProperties ids = {.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_ID_PROPERTIES};
        VkPhysicalDeviceProperties2 props = {
                .sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2, .pNext = &ids};
        properties(device, &props);
        memcpy(config->device_uuid, ids.deviceUUID, VK_UUID_SIZE);
        memcpy(config->driver_uuid, ids.driverUUID, VK_UUID_SIZE);
    }
    destroyInstance(instance, NULL);
    return found;
}

static bool load(const char *dll) {
    void *egl = dlopen("libEGL.so", RTLD_NOW | RTLD_LOCAL);
    void *gles = dlopen("libGLESv3.so", RTLD_NOW | RTLD_LOCAL);
    void *vulkan = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    void *library = dlopen("libbloodframe.so", RTLD_NOW | RTLD_LOCAL);
    if (!egl || !gles || !vulkan || !library) {
        LOG("a required library is missing");
        return false;
    }
#define LOAD_FROM(handle, name) if (!(p_##name = (__typeof__(&name)) dlsym(handle, #name))) return false;
#define LOAD_GL(name) LOAD_FROM(gles, name)
#define LOAD_EGL(name) LOAD_FROM(egl, name)
#define LOAD_BB(name) LOAD_FROM(library, name)
    GL_FUNCS(LOAD_GL)
    EGL_FUNCS(LOAD_EGL)
    BB_FUNCS(LOAD_BB)

    context = p_eglGetCurrentContext();
    display = p_eglGetCurrentDisplay();
    if (context == EGL_NO_CONTEXT) {
        LOG("this renderer doesn't use the system's OpenGL ES, not supported");
        return false;
    }
#define EXT(target, type, name) if (!(target = (type) p_eglGetProcAddress(name))) { LOG("missing " name); return false; }
    EXT(p_createSync, PFNEGLCREATESYNCKHRPROC, "eglCreateSyncKHR")
    EXT(p_destroySync, PFNEGLDESTROYSYNCKHRPROC, "eglDestroySyncKHR")
    EXT(p_waitSync, PFNEGLWAITSYNCKHRPROC, "eglWaitSyncKHR")
    EXT(p_dupFence, PFNEGLDUPNATIVEFENCEFDANDROIDPROC, "eglDupNativeFenceFDANDROID")
    EXT(p_createImage, PFNEGLCREATEIMAGEKHRPROC, "eglCreateImageKHR")
    EXT(p_destroyImage, PFNEGLDESTROYIMAGEKHRPROC, "eglDestroyImageKHR")
    EXT(p_clientBuffer, PFNEGLGETNATIVECLIENTBUFFERANDROIDPROC, "eglGetNativeClientBufferANDROID")
    EXT(p_presentationTime, PFNEGLPRESENTATIONTIMEANDROIDPROC, "eglPresentationTimeANDROID")
    EXT(p_imageTarget, PFNGLEGLIMAGETARGETTEXTURE2DOESPROC, "glEGLImageTargetTexture2DOES")

    static BbLsfgConfig config;
    PFN_vkGetInstanceProcAddr gipa = (PFN_vkGetInstanceProcAddr) dlsym(vulkan, "vkGetInstanceProcAddr");
    config.vk_get_instance_proc_addr = (void *) gipa;
    config.dll_path = dll;
    config.flow_scale = 1.0f;
    config.performance = 1;
    config.generation_count = 1;
    config.shared_format = VK_FORMAT_R8G8B8A8_UNORM;
    config.fp16 = 1;
    char error[512] = {0};
    if (!gipa || !query_gpu(gipa, &config)) {
        LOG("could not query the GPU");
        return false;
    }
    if (p_bb_lsfg_init(&config, &info, error, sizeof(error)) != 0) {
        LOG("init failed: %s", error);
        return false;
    }
    return true;
}

static void release_images(void) {
    if (lsfg >= 0) p_bb_lsfg_destroy_context(lsfg);
    lsfg = -1;
    if (framebuffers[0]) p_glDeleteFramebuffers(4, framebuffers);
    if (textures[0]) p_glDeleteTextures(4, textures);
    memset(framebuffers, 0, sizeof(framebuffers));
    memset(textures, 0, sizeof(textures));
    for (int i = 0; i < 3; i++) {
        if (images[i]) p_destroyImage(display, images[i]);
        if (buffers[i]) AHardwareBuffer_release(buffers[i]);
        images[i] = NULL;
        buffers[i] = NULL;
    }
    if (batchFd >= 0) close(batchFd);
    batchFd = -1;
    frame = 0;
}

static bool create_images(void) {
    double scale = 1.0;
    while ((double) width * height * scale * scale > MAX_PIXELS) scale -= 0.01;
    smallWidth = (int) (width * scale) & ~1;
    smallHeight = (int) (height * scale) & ~1;

    GLint oldTexture, oldRead, oldDraw;
    p_glGetIntegerv(GL_TEXTURE_BINDING_2D, &oldTexture);
    p_glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING, &oldRead);
    p_glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING, &oldDraw);
    while (p_glGetError() != GL_NO_ERROR);

    bool ok = true;
    p_glGenTextures(4, textures);
    p_glGenFramebuffers(4, framebuffers);
    for (int i = 0; i < 4 && ok; i++) {
        p_glBindTexture(GL_TEXTURE_2D, textures[i]);
        if (i < 3) {
            AHardwareBuffer_Desc desc = {
                    .width = (uint32_t) smallWidth, .height = (uint32_t) smallHeight, .layers = 1,
                    .format = AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM,
                    .usage = i < 2 ? info.input_ahb_usage : info.output_ahb_usage};
            if (AHardwareBuffer_allocate(&desc, &buffers[i]) != 0) { ok = false; break; }
            const EGLint attributes[] = {EGL_IMAGE_PRESERVED_KHR, EGL_TRUE, EGL_NONE};
            images[i] = p_createImage(display, EGL_NO_CONTEXT, EGL_NATIVE_BUFFER_ANDROID,
                                      p_clientBuffer(buffers[i]), attributes);
            if (!images[i]) { ok = false; break; }
            p_imageTarget(GL_TEXTURE_2D, images[i]);
        } else {
            p_glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, width, height);
        }
        p_glBindFramebuffer(GL_FRAMEBUFFER, framebuffers[i]);
        p_glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, textures[i], 0);
        ok = p_glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE
             && p_glGetError() == GL_NO_ERROR;
    }

    p_glBindTexture(GL_TEXTURE_2D, oldTexture);
    p_glBindFramebuffer(GL_READ_FRAMEBUFFER, oldRead);
    p_glBindFramebuffer(GL_DRAW_FRAMEBUFFER, oldDraw);
    if (!ok) {
        LOG("could not create the shared images");
        return false;
    }

    char error[512] = {0};
    lsfg = p_bb_lsfg_create_context(buffers[0], buffers[1], &buffers[2], 1, smallWidth, smallHeight,
                                    VK_FORMAT_R8G8B8A8_UNORM, error, sizeof(error));
    if (lsfg < 0) {
        LOG("context failed: %s", error);
        return false;
    }
    LOG("running, screen %dx%d, generating at %dx%d", width, height, smallWidth, smallHeight);
    return true;
}

// Makes the GPU wait for a sync file; takes ownership of the descriptor
static void wait_fence(int fd) {
    if (fd < 0) return;
    const EGLint attributes[] = {EGL_SYNC_NATIVE_FENCE_FD_ANDROID, fd, EGL_NONE};
    EGLSyncKHR sync = p_createSync(display, EGL_SYNC_NATIVE_FENCE_ANDROID, attributes);
    if (sync != EGL_NO_SYNC_KHR) {
        p_waitSync(display, sync, 0);
        p_destroySync(display, sync);
    } else {
        struct pollfd wait = {.fd = fd, .events = POLLIN};
        poll(&wait, 1, 1000);
        close(fd);
    }
}

// A sync file for the GL work submitted so far, or -1 after waiting for it here
static int make_fence(void) {
    EGLSyncKHR sync = p_createSync(display, EGL_SYNC_NATIVE_FENCE_ANDROID, NULL);
    if (sync == EGL_NO_SYNC_KHR) {
        p_glFinish();
        return -1;
    }
    p_glFlush();
    int fd = p_dupFence(display, sync);
    p_destroySync(display, sync);
    if (fd < 0) p_glFinish();
    return fd;
}

// Copies between the screen (0) and the framebuffers, scaling if the sizes differ
static void copy(GLuint from, int fromWidth, int fromHeight, GLuint to, int toWidth, int toHeight) {
    p_glBindFramebuffer(GL_READ_FRAMEBUFFER, from);
    p_glBindFramebuffer(GL_DRAW_FRAMEBUFFER, to);
    p_glBlitFramebuffer(0, 0, fromWidth, fromHeight, 0, 0, toWidth, toHeight, GL_COLOR_BUFFER_BIT,
                        fromWidth == toWidth && fromHeight == toHeight ? GL_NEAREST : GL_LINEAR);
}

static void stop(void) {
    release_images();
    state = -1;
    LOG("turned off");
}

void framegen_before_swap(EGLSurface surface, EGLBoolean (*swap)(EGLDisplay, EGLSurface)) {
    if (state < 0) return;
    if (state == 0) {
        const char *dll = getenv("POJAV_FRAMEGEN_DLL");
        if (!dll || !load(dll)) {
            state = -1;
            return;
        }
        state = 1;
    }
    // Framebuffers are not shared between contexts
    if (p_eglGetCurrentContext() != context) return;

    EGLint newWidth = 0, newHeight = 0;
    p_eglQuerySurface(display, surface, EGL_WIDTH, &newWidth);
    p_eglQuerySurface(display, surface, EGL_HEIGHT, &newHeight);
    if (newWidth < 64 || newHeight < 64) return;
    if (newWidth != width || newHeight != height || lsfg < 0) {
        release_images();
        width = newWidth;
        height = newHeight;
        if (!create_images()) {
            stop();
            return;
        }
    }

    int64_t time = now_ns();
    int64_t delta = time - lastSwap;
    lastSwap = time;
    if (delta > 100000000ll) delta = 100000000ll;
    interval = interval ? (interval * 7 + delta) / 8 : delta;

    GLint oldRead, oldDraw, oldReadBuffer;
    p_glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING, &oldRead);
    p_glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING, &oldDraw);
    GLboolean scissor = p_glIsEnabled(GL_SCISSOR_TEST);
    if (scissor) p_glDisable(GL_SCISSOR_TEST);
    p_glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
    p_glGetIntegerv(GL_READ_BUFFER, &oldReadBuffer);
    p_glReadBuffer(GL_BACK);

    // The library must be done with the previous inputs before one gets overwritten
    wait_fence(batchFd);
    batchFd = -1;
    copy(0, width, height, framebuffers[3], width, height);
    copy(0, width, height, framebuffers[frame % 2], smallWidth, smallHeight);

    uint32_t generate = frame > 0 ? 1 : 0;
    BbLsfgPresent out = {.out_ready_fd = {-1, -1, -1}, .batch_complete_fd = -1};
    char error[512] = {0};
    bool ok = p_bb_lsfg_present(lsfg, make_fence(), generate, &out, error, sizeof(error)) == 0;
    batchFd = out.batch_complete_fd;
    if (ok && generate) {
        wait_fence(out.out_ready_fd[0]);
        copy(framebuffers[2], smallWidth, smallHeight, 0, width, height);
        p_presentationTime(display, surface, time);
        if (swap(display, surface)) generatedCount++;
        if (time - countedSince >= 1000000000ll) {
            generatedFps = (int) (generatedCount * 1000000000ll / (time - countedSince));
            generatedCount = 0;
            countedSince = time;
        }
        // The real frame follows half a frame later, so both are spaced evenly
        copy(framebuffers[3], width, height, 0, width, height);
        p_presentationTime(display, surface, time + interval / 2);
    }
    frame++;

    p_glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
    p_glReadBuffer(oldReadBuffer);
    p_glBindFramebuffer(GL_READ_FRAMEBUFFER, oldRead);
    p_glBindFramebuffer(GL_DRAW_FRAMEBUFFER, oldDraw);
    if (scissor) p_glEnable(GL_SCISSOR_TEST);

    if (!ok) {
        LOG("generation failed: %s", error);
        stop();
    } else if (frame % 600 == 0) {
        LOG("real frame rate %.1f", 1e9 / (double) interval);
    }
}
