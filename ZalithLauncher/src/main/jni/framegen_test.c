// Self test for frame generation: can this GPU run libbloodframe.so with the user's Lossless.dll?
#define VK_NO_PROTOTYPES
#include <android/hardware_buffer.h>
#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include <stdarg.h>
#include <stdio.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <vulkan/vulkan.h>

#include "bb_lsfg.h"

static FILE *report;

// Every line is flushed, so the report survives a driver crash
static void say(const char *fmt, ...) {
    char line[1024];
    va_list args;
    va_start(args, fmt);
    vsnprintf(line, sizeof(line), fmt, args);
    va_end(args);
    __android_log_print(ANDROID_LOG_INFO, "framegen_test", "%s", line);
    if (report) {
        fprintf(report, "%s\n", line);
        fflush(report);
    }
}

static double now_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000.0 + t.tv_nsec / 1e6;
}

static int query_gpu(PFN_vkGetInstanceProcAddr gipa, BbLsfgConfig *config) {
    PFN_vkCreateInstance createInstance = (PFN_vkCreateInstance) gipa(NULL, "vkCreateInstance");
    VkApplicationInfo app = {.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO, .apiVersion = VK_API_VERSION_1_1};
    VkInstanceCreateInfo info = {.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO, .pApplicationInfo = &app};
    VkInstance instance;
    if (!createInstance || createInstance(&info, NULL, &instance) != VK_SUCCESS) return -1;

    PFN_vkDestroyInstance destroyInstance = (PFN_vkDestroyInstance) gipa(instance, "vkDestroyInstance");
    PFN_vkEnumeratePhysicalDevices enumerate =
            (PFN_vkEnumeratePhysicalDevices) gipa(instance, "vkEnumeratePhysicalDevices");
    PFN_vkGetPhysicalDeviceProperties2 properties =
            (PFN_vkGetPhysicalDeviceProperties2) gipa(instance, "vkGetPhysicalDeviceProperties2");
    uint32_t count = 1;
    VkPhysicalDevice device;
    if (!properties || enumerate(instance, &count, &device) < 0 || count == 0) {
        destroyInstance(instance, NULL);
        return -1;
    }
    VkPhysicalDeviceIDProperties ids = {.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_ID_PROPERTIES};
    VkPhysicalDeviceProperties2 props = {
            .sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2, .pNext = &ids};
    properties(device, &props);
    memcpy(config->device_uuid, ids.deviceUUID, VK_UUID_SIZE);
    memcpy(config->driver_uuid, ids.driverUUID, VK_UUID_SIZE);
    say("GPU: %s", props.properties.deviceName);
    say("Vulkan %u.%u.%u, driver %u", VK_VERSION_MAJOR(props.properties.apiVersion),
        VK_VERSION_MINOR(props.properties.apiVersion), VK_VERSION_PATCH(props.properties.apiVersion),
        props.properties.driverVersion);
    destroyInstance(instance, NULL);
    return 0;
}

#define SYM(name) __typeof__(&name) name##_p = (__typeof__(&name)) dlsym(library, #name); \
    if (!name##_p) { say("Missing symbol " #name); return; }

static void run_case(void *library, const BbLsfgConfig *base, int performance, uint32_t width, uint32_t height) {
    SYM(bb_lsfg_init)
    SYM(bb_lsfg_create_context)
    SYM(bb_lsfg_present)
    SYM(bb_lsfg_wait)
    SYM(bb_lsfg_destroy_context)
    SYM(bb_lsfg_shutdown)
    SYM(bb_lsfg_shader_set)

    char err[512] = {0};
    BbLsfgConfig config = *base;
    config.performance = performance;
    BbLsfgInfo info = {0};
    say("");
    say("== %ux%u, %s model", width, height, performance ? "performance" : "quality");
    if (bb_lsfg_init_p(&config, &info, err, sizeof(err)) != 0) {
        say("Init failed: %s", err);
        return;
    }

    AHardwareBuffer *buffers[3] = {0};
    for (int i = 0; i < 3; i++) {
        AHardwareBuffer_Desc desc = {
                .width = width, .height = height, .layers = 1,
                .format = AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM,
                .usage = i < 2 ? info.input_ahb_usage : info.output_ahb_usage};
        if (AHardwareBuffer_allocate(&desc, &buffers[i]) != 0) {
            say("Could not allocate shared buffer %d", i);
            goto done;
        }
    }

    int context = bb_lsfg_create_context_p(buffers[0], buffers[1], &buffers[2], 1, width, height,
                                           config.shared_format, err, sizeof(err));
    if (context < 0) {
        say("Context failed: %s", err);
        goto done;
    }
    char reason[512] = {0};
    int set = bb_lsfg_shader_set_p(reason, sizeof(reason));
    say("Shader set %d: %s", set, reason);

    const int warmup = 3, frames = 30;
    double start = 0;
    int i;
    for (i = 0; i < warmup + frames; i++) {
        if (i == warmup) start = now_ms();
        BbLsfgPresent out = {.out_ready_fd = {-1, -1, -1}, .batch_complete_fd = -1};
        int result = bb_lsfg_present_p(context, -1, 1, &out, err, sizeof(err));
        if (result == 0) result = bb_lsfg_wait_p(context, 5000000000ull);
        for (int f = 0; f < 3; f++) if (out.out_ready_fd[f] >= 0) close(out.out_ready_fd[f]);
        if (out.batch_complete_fd >= 0) close(out.batch_complete_fd);
        if (result != 0) {
            say("Generation failed on frame %d: %s", i, err);
            break;
        }
    }
    if (i == warmup + frames) {
        double each = (now_ms() - start) / frames;
        say("OK: %.1f ms per generated frame (at most %.0f per second)", each, 1000.0 / each);
    }
    bb_lsfg_destroy_context_p(context);

done:
    for (int i2 = 0; i2 < 3; i2++) if (buffers[i2]) AHardwareBuffer_release(buffers[i2]);
    bb_lsfg_shutdown_p();
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_feature_FrameGenTest_run(JNIEnv *env, jobject thiz, jstring dll, jstring out) {
    const char *dllPath = (*env)->GetStringUTFChars(env, dll, NULL);
    const char *outPath = (*env)->GetStringUTFChars(env, out, NULL);
    report = fopen(outPath, "w");

    say("Frame generation test");
    void *library = dlopen("libbloodframe.so", RTLD_NOW | RTLD_LOCAL);
    void *vulkan = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (!library) {
        say("Frame generation library not available: %s", dlerror());
    } else if (!vulkan) {
        say("Vulkan is not available");
    } else {
        PFN_vkGetInstanceProcAddr gipa = (PFN_vkGetInstanceProcAddr) dlsym(vulkan, "vkGetInstanceProcAddr");
        BbLsfgConfig config = {
                .vk_get_instance_proc_addr = (void *) gipa,
                .dll_path = dllPath,
                .flow_scale = 1.0f,
                .generation_count = 1,
                .shared_format = VK_FORMAT_R8G8B8A8_UNORM,
                .fp16 = 1};
        if (!gipa || query_gpu(gipa, &config) != 0) {
            say("Could not query the GPU");
        } else {
            run_case(library, &config, 1, 1280, 720);
            run_case(library, &config, 0, 1280, 720);
            run_case(library, &config, 1, 1920, 1080);
        }
    }
    say("");
    say("DONE");

    if (report) fclose(report);
    report = NULL;
    (*env)->ReleaseStringUTFChars(env, dll, dllPath);
    (*env)->ReleaseStringUTFChars(env, out, outPath);
}
