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

// Shared images: 2 inputs and up to 3 generated outputs. The last slot keeps the real frame at full size
#define MAX_GENERATED 3
#define SHARED (2 + MAX_GENERATED)
#define SAVED SHARED
#define SLOTS (SHARED + 1)

#define GL_FUNCS(X) X(glGenTextures) X(glDeleteTextures) X(glBindTexture) X(glTexStorage2D) \
    X(glGenFramebuffers) X(glDeleteFramebuffers) X(glBindFramebuffer) X(glFramebufferTexture2D) \
    X(glCheckFramebufferStatus) X(glBlitFramebuffer) X(glGetIntegerv) X(glIsEnabled) X(glEnable) \
    X(glDisable) X(glReadPixels) X(glBindBuffer) X(glPixelStorei) X(glScissor) X(glClearColor) X(glClear) X(glGetFloatv) X(glReadBuffer) X(glFlush) X(glFinish) X(glGetError)
#define EGL_FUNCS(X) X(eglGetCurrentContext) X(eglGetCurrentDisplay) X(eglGetProcAddress) X(eglQuerySurface) X(eglSwapInterval)
#define BB_FUNCS(X) X(bb_lsfg_init) X(bb_lsfg_create_context) X(bb_lsfg_present) X(bb_lsfg_destroy_context) X(bb_lsfg_shutdown)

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

static int state; // 0: not loaded, 1: loaded, -1: off for good
// Chosen in the game menu, applied on the next frame
static volatile int wantedCount, wantedFlow = 50, wantedHeight = 540, refreshRate = 60;
static int count, flow, genHeight; // what is running now, count 0: nothing
// Set while the screen can't show any more frames than the game already renders
static bool paused;
static int64_t pausedChangedAt;
static EGLContext context;
static EGLDisplay display;
static BbLsfgInfo info;
static int lsfg = -1;
static int width, height, smallWidth, smallHeight;
static AHardwareBuffer *buffers[SHARED];
static EGLImageKHR images[SHARED];
static GLuint textures[SLOTS], framebuffers[SLOTS];
static uint64_t frame;
static int batchFd = -1;
static int64_t lastSwap, interval;
static volatile int generatedFps;
static int generatedCount;
static int64_t countedSince;

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_CallbackBridge_setFrameGeneration(JNIEnv *env, jclass clazz, jint generated, jint flowPercent,
        jint maxHeight, jint refresh) {
    wantedCount = generated < 0 ? 0 : generated > MAX_GENERATED ? MAX_GENERATED : generated;
    wantedFlow = flowPercent < 25 ? 25 : flowPercent > 100 ? 100 : flowPercent;
    wantedHeight = maxHeight < 360 ? 360 : maxHeight > 1080 ? 1080 : maxHeight;
    refreshRate = refresh < 30 ? 60 : refresh;
}

JNIEXPORT jint JNICALL
Java_org_lwjgl_glfw_CallbackBridge_getGeneratedFps(JNIEnv *env, jclass clazz) {
    if (!count) {
        // LSFG isn't running, so report what Win-FG adds, if it's loaded
        static int (*winfgFps)(void);
        if (!winfgFps) {
            void *winfg = dlopen("libwinfg.so", RTLD_NOW | RTLD_NOLOAD);
            if (winfg) winfgFps = (int (*)(void)) dlsym(winfg, "winfg_shim_generated_fps");
        }
        return winfgFps ? winfgFps() : 0;
    }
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

static bool load(void) {
    void *egl = dlopen("libEGL.so", RTLD_NOW | RTLD_LOCAL);
    void *gles = dlopen("libGLESv3.so", RTLD_NOW | RTLD_LOCAL);
    void *library = dlopen("libbloodframe.so", RTLD_NOW | RTLD_LOCAL);
    if (!egl || !gles || !library) {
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

    return true;
}

static bool start_runtime(const char *dll) {
    void *vulkan = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (!vulkan) return false;
    BbLsfgConfig config = {0};
    PFN_vkGetInstanceProcAddr gipa = (PFN_vkGetInstanceProcAddr) dlsym(vulkan, "vkGetInstanceProcAddr");
    config.vk_get_instance_proc_addr = (void *) gipa;
    config.dll_path = dll;
    config.flow_scale = (float) flow / 100.0f;
    config.performance = 1;
    config.generation_count = count;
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
    LOG("%dx, optical flow %d%%", count + 1, flow);
    return true;
}

static void release_images(void) {
    if (lsfg >= 0) p_bb_lsfg_destroy_context(lsfg);
    lsfg = -1;
    if (framebuffers[0]) p_glDeleteFramebuffers(SLOTS, framebuffers);
    if (textures[0]) p_glDeleteTextures(SLOTS, textures);
    memset(framebuffers, 0, sizeof(framebuffers));
    memset(textures, 0, sizeof(textures));
    for (int i = 0; i < SHARED; i++) {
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
    double maxPixels = genHeight * genHeight * 16.0 / 9.0;
    while ((double) width * height * scale * scale > maxPixels) scale -= 0.01;
    smallWidth = (int) (width * scale) & ~1;
    smallHeight = (int) (height * scale) & ~1;

    GLint oldTexture, oldRead, oldDraw;
    p_glGetIntegerv(GL_TEXTURE_BINDING_2D, &oldTexture);
    p_glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING, &oldRead);
    p_glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING, &oldDraw);
    while (p_glGetError() != GL_NO_ERROR);

    bool ok = true;
    p_glGenTextures(SLOTS, textures);
    p_glGenFramebuffers(SLOTS, framebuffers);
    for (int i = 0; i < SLOTS && ok; i++) {
        if (i >= 2 + count && i != SAVED) continue;
        p_glBindTexture(GL_TEXTURE_2D, textures[i]);
        if (i != SAVED) {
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
    lsfg = p_bb_lsfg_create_context(buffers[0], buffers[1], &buffers[2], (uint32_t) count, smallWidth, smallHeight,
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

// Test build: how different the generated frame is from the two it sits between
static void compare_frames(GLuint generated, GLuint previous, GLuint current, int imageWidth, int imageHeight) {
    static uint8_t pixels[3][128 * 128 * 4];
    static int calls, logged;
    if (logged >= 60 || calls++ % 15 || imageWidth < 128 || imageHeight < 128) return;

    GLint pack, rowLength;
    p_glGetIntegerv(GL_PIXEL_PACK_BUFFER_BINDING, &pack);
    p_glGetIntegerv(GL_PACK_ROW_LENGTH, &rowLength);
    p_glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
    p_glPixelStorei(GL_PACK_ROW_LENGTH, 0);
    const GLuint from[3] = {generated, previous, current};
    for (int i = 0; i < 3; i++) {
        p_glBindFramebuffer(GL_READ_FRAMEBUFFER, from[i]);
        // Below and left of the middle, away from the crosshair
        p_glReadPixels(imageWidth / 2 - 192, imageHeight / 2 - 128, 128, 128, GL_RGBA, GL_UNSIGNED_BYTE, pixels[i]);
    }
    p_glPixelStorei(GL_PACK_ROW_LENGTH, rowLength);
    p_glBindBuffer(GL_PIXEL_PACK_BUFFER, (GLuint) pack);

    double moved = 0, fromPrevious = 0, fromCurrent = 0;
    for (int i = 0; i < 128 * 128 * 4; i++) {
        if (i % 4 == 3) continue;
        moved += abs(pixels[1][i] - pixels[2][i]);
        fromPrevious += abs(pixels[0][i] - pixels[1][i]);
        fromCurrent += abs(pixels[0][i] - pixels[2][i]);
    }
    const double values = 128 * 128 * 3;
    if (moved / values < 3) return; // the picture is still, nothing to tell
    logged++;
    LOG("check: moved=%.1f generated-previous=%.1f generated-current=%.1f",
        moved / values, fromPrevious / values, fromCurrent / values);
}

// Copies between the screen (0) and the framebuffers, scaling if the sizes differ
static void copy(GLuint from, int fromWidth, int fromHeight, GLuint to, int toWidth, int toHeight) {
    p_glBindFramebuffer(GL_READ_FRAMEBUFFER, from);
    p_glBindFramebuffer(GL_DRAW_FRAMEBUFFER, to);
    p_glBlitFramebuffer(0, 0, fromWidth, fromHeight, 0, 0, toWidth, toHeight, GL_COLOR_BUFFER_BIT,
                        fromWidth == toWidth && fromHeight == toHeight ? GL_NEAREST : GL_LINEAR);
}

static void stop_runtime(void) {
    if (!count) return;
    release_images();
    p_bb_lsfg_shutdown();
    count = 0;
}

static void stop(void) {
    stop_runtime();
    state = -1;
    LOG("turned off");
}

void framegen_before_swap(EGLSurface surface, EGLBoolean (*swap)(EGLDisplay, EGLSurface)) {
    const char *dll = getenv("POJAV_FRAMEGEN_DLL");
    int newCount = wantedCount, newFlow = wantedFlow;
    if (state < 0 || !dll || (state == 0 && newCount == 0)) return;
    if (state == 0) {
        if (!load()) {
            state = -1;
            return;
        }
        state = 1;
    }
    // Framebuffers are not shared between contexts
    if (p_eglGetCurrentContext() != context) return;

    if (newCount != count || (count && newFlow != flow)) {
        stop_runtime();
        if (newCount == 0) return;
        count = newCount;
        flow = newFlow;
        if (!start_runtime(dll)) {
            count = 0;
            state = -1;
            return;
        }
    }
    if (!count) return;

    EGLint newWidth = 0, newHeight = 0;
    p_eglQuerySurface(display, surface, EGL_WIDTH, &newWidth);
    p_eglQuerySurface(display, surface, EGL_HEIGHT, &newHeight);
    if (newWidth < 64 || newHeight < 64) return;
    if (newWidth != width || newHeight != height || lsfg < 0 || genHeight != wantedHeight) {
        genHeight = wantedHeight;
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

    // Pause when more frames would be wasted, resume when the game drops below the refresh rate.
    // Waits a few seconds between changes so it doesn't flap
    double fps = 1e9 / (double) (interval > 0 ? interval : 1);
    bool pause = fps * (count + 1) > refreshRate * (paused ? 1.05 : 1.15);
    if (pause != paused && time - pausedChangedAt > 3000000000ll) {
        paused = pause;
        pausedChangedAt = time;
        generatedFps = 0;
        generatedCount = 0;
        LOG("%s at %.0f fps on a %d Hz screen", paused ? "paused" : "resumed", fps, refreshRate);
    }
    if (paused) {
        // The saved inputs go stale, so start over when resuming
        frame = 0;
        return;
    }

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
    copy(0, width, height, framebuffers[SAVED], width, height);
    copy(0, width, height, framebuffers[frame % 2], smallWidth, smallHeight);

    uint32_t generate = frame > 0 ? (uint32_t) count : 0;
    BbLsfgPresent out = {.out_ready_fd = {-1, -1, -1}, .batch_complete_fd = -1};
    char error[512] = {0};
    bool ok = p_bb_lsfg_present(lsfg, make_fence(), generate, &out, error, sizeof(error)) == 0;
    batchFd = out.batch_complete_fd;
    if (ok && generate) {
        // Spread evenly over the time of one real frame, which follows last
        // With VSync off a newer frame replaces the queued one, so generated frames never show
        p_eglSwapInterval(display, 1);
        for (int i = 0; i < count; i++) {
            wait_fence(out.out_ready_fd[i]);
            if (i == 0) {
                compare_frames(framebuffers[2], framebuffers[(frame + 1) % 2], framebuffers[frame % 2],
                               smallWidth, smallHeight);
            }
            copy(framebuffers[2 + i], smallWidth, smallHeight, 0, width, height);
            // Test build: red square in the top left corner of every generated frame
            {
                GLint box[4];
                GLfloat color[4];
                p_glGetIntegerv(GL_SCISSOR_BOX, box);
                p_glGetFloatv(GL_COLOR_CLEAR_VALUE, color);
                p_glEnable(GL_SCISSOR_TEST);
                p_glScissor(0, height - 100, 100, 100);
                p_glClearColor(1, 0, 0, 1);
                p_glClear(GL_COLOR_BUFFER_BIT);
                p_glDisable(GL_SCISSOR_TEST);
                p_glScissor(box[0], box[1], box[2], box[3]);
                p_glClearColor(color[0], color[1], color[2], color[3]);
            }
            p_presentationTime(display, surface, time + interval * i / (count + 1));
            if (swap(display, surface)) generatedCount++;
        }
        if (time - countedSince >= 1000000000ll) {
            generatedFps = (int) (generatedCount * 1000000000ll / (time - countedSince));
            generatedCount = 0;
            countedSince = time;
        }
        copy(framebuffers[SAVED], width, height, 0, width, height);
        p_presentationTime(display, surface, time + interval * count / (count + 1));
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
