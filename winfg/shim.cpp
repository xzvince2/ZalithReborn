// Stands in for libvulkan.so: the launcher hands this library to the renderer instead of the real
// loader, and every call passes through Win-FG the way it would if the system had loaded it as a layer.
// (Android doesn't load layers into release apps.)
#include <dlfcn.h>
#include <cstring>
#include <cstdio>
#include <atomic>
#include <cstdlib>
#include <cerrno>
#include <ctime>
#include <vulkan/vulkan.h>
#include <vulkan/vk_layer.h>

#define EXPORT extern "C" __attribute__((visibility("default")))

extern "C" VkResult VKAPI_CALL winfg_CreateInstance(const VkInstanceCreateInfo*, const VkAllocationCallbacks*, VkInstance*);
extern "C" VkResult VKAPI_CALL winfg_CreateDevice(VkPhysicalDevice, const VkDeviceCreateInfo*,
                                                  const VkAllocationCallbacks*, VkDevice*);
extern "C" PFN_vkVoidFunction VKAPI_CALL winfg_GetInstanceProcAddr(VkInstance, const char*);
extern "C" PFN_vkVoidFunction VKAPI_CALL winfg_GetDeviceProcAddr(VkDevice, const char*);

static PFN_vkGetInstanceProcAddr realGipa;
static PFN_vkGetDeviceProcAddr realGdpa;
static VkInstance lastInstance;

// Frames generated = presents that reach the driver minus presents the game asked for
static std::atomic<int> gamePresents, driverPresents, generatedFps;
static std::atomic<long long> countedSince;
static PFN_vkQueuePresentKHR driverPresent;

static long long nowNs() {
    timespec t{};
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000000000ll + t.tv_nsec;
}

// "fpscap" in the launcher's config file limits the game's frames; 0 is unlimited
static void limitFps() {
    static long long checkedAt, next;
    static int cap;
    long long now = nowNs();
    if (now - checkedAt > 500000000ll) {
        checkedAt = now;
        cap = 0;
        const char *path = std::getenv("WIN_FG_CONF");
        if (FILE *file = path ? std::fopen(path, "r") : nullptr) {
            char line[128];
            while (std::fgets(line, sizeof(line), file)) std::sscanf(line, "fpscap = %d", &cap);
            std::fclose(file);
        }
    }
    if (cap <= 0) return;
    long long period = 1000000000ll / cap;
    if (next > now && next - now <= period) {
        timespec until{(time_t) (next / 1000000000ll), (long) (next % 1000000000ll)};
        while (clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, &until, nullptr) == EINTR) {}
        next += period;
    } else {
        next = now + period;
    }
}

EXPORT int winfg_shim_generated_fps() {
    // Stale after two seconds without frames
    return nowNs() - countedSince > 2000000000ll ? 0 : generatedFps.load();
}

static VKAPI_ATTR VkResult VKAPI_CALL countDriverPresent(VkQueue queue, const VkPresentInfoKHR *info) {
    driverPresents++;
    return driverPresent(queue, info);
}

static VKAPI_ATTR VkResult VKAPI_CALL countGamePresent(VkQueue queue, const VkPresentInfoKHR *info) {
    limitFps();
    gamePresents++;
    auto present = (PFN_vkQueuePresentKHR) winfg_GetInstanceProcAddr(VK_NULL_HANDLE, "vkQueuePresentKHR");
    VkResult result = present(queue, info);
    long long now = nowNs(), elapsed = now - countedSince;
    if (elapsed >= 1000000000ll) {
        long long extra = driverPresents.exchange(0) - gamePresents.exchange(0);
        generatedFps = extra > 0 ? (int) (extra * 1000000000ll / elapsed) : 0;
        countedSince = now;
    }
    return result;
}

static VKAPI_ATTR PFN_vkVoidFunction VKAPI_CALL nextGdpa(VkDevice device, const char *name) {
    PFN_vkVoidFunction function = realGdpa(device, name);
    if (function && !std::strcmp(name, "vkQueuePresentKHR")) {
        driverPresent = (PFN_vkQueuePresentKHR) function;
        return (PFN_vkVoidFunction) countDriverPresent;
    }
    return function;
}

EXPORT void winfg_shim_set_loader(void *loader) {
    realGipa = (PFN_vkGetInstanceProcAddr) dlsym(loader, "vkGetInstanceProcAddr");
    std::printf("winfg: frame generation for Vulkan is on\n");
    std::fflush(stdout);
}

// What the layer sees as "the next one down": the real loader, without the structure added for the layer
static VKAPI_ATTR VkResult VKAPI_CALL nextCreateInstance(const VkInstanceCreateInfo *info,
        const VkAllocationCallbacks *allocator, VkInstance *instance) {
    VkInstanceCreateInfo copy = *info;
    copy.pNext = static_cast<const VkBaseInStructure *>(info->pNext)->pNext;
    auto create = (PFN_vkCreateInstance) realGipa(VK_NULL_HANDLE, "vkCreateInstance");
    VkResult result = create(&copy, allocator, instance);
    if (result == VK_SUCCESS) {
        lastInstance = *instance;
        realGdpa = (PFN_vkGetDeviceProcAddr) realGipa(*instance, "vkGetDeviceProcAddr");
    }
    return result;
}

static VKAPI_ATTR VkResult VKAPI_CALL nextCreateDevice(VkPhysicalDevice physical, const VkDeviceCreateInfo *info,
        const VkAllocationCallbacks *allocator, VkDevice *device) {
    VkDeviceCreateInfo copy = *info;
    copy.pNext = static_cast<const VkBaseInStructure *>(info->pNext)->pNext;
    auto create = (PFN_vkCreateDevice) realGipa(lastInstance, "vkCreateDevice");
    return create(physical, &copy, allocator, device);
}

EXPORT VKAPI_ATTR PFN_vkVoidFunction VKAPI_CALL vkGetDeviceProcAddr(VkDevice device, const char *name);

static VKAPI_ATTR PFN_vkVoidFunction VKAPI_CALL nextGipa(VkInstance instance, const char *name) {
    if (!std::strcmp(name, "vkCreateInstance")) return (PFN_vkVoidFunction) nextCreateInstance;
    if (!std::strcmp(name, "vkCreateDevice")) return (PFN_vkVoidFunction) nextCreateDevice;
    return realGipa(instance, name);
}

static VKAPI_ATTR VkResult VKAPI_CALL shimCreateInstance(const VkInstanceCreateInfo *info,
        const VkAllocationCallbacks *allocator, VkInstance *instance) {
    VkLayerInstanceLink link = {};
    link.pfnNextGetInstanceProcAddr = nextGipa;
    VkLayerInstanceCreateInfo chain = {};
    chain.sType = VK_STRUCTURE_TYPE_LOADER_INSTANCE_CREATE_INFO;
    chain.function = VK_LAYER_LINK_INFO;
    chain.u.pLayerInfo = &link;
    chain.pNext = info->pNext;
    VkInstanceCreateInfo copy = *info;
    copy.pNext = &chain;
    return winfg_CreateInstance(&copy, allocator, instance);
}

static VKAPI_ATTR VkResult VKAPI_CALL shimCreateDevice(VkPhysicalDevice physical, const VkDeviceCreateInfo *info,
        const VkAllocationCallbacks *allocator, VkDevice *device) {
    VkLayerDeviceLink link = {};
    link.pfnNextGetInstanceProcAddr = nextGipa;
    link.pfnNextGetDeviceProcAddr = nextGdpa;
    VkLayerDeviceCreateInfo chain = {};
    chain.sType = VK_STRUCTURE_TYPE_LOADER_DEVICE_CREATE_INFO;
    chain.function = VK_LAYER_LINK_INFO;
    chain.u.pLayerInfo = &link;
    chain.pNext = info->pNext;
    VkDeviceCreateInfo copy = *info;
    copy.pNext = &chain;
    return winfg_CreateDevice(physical, &copy, allocator, device);
}

EXPORT VKAPI_ATTR PFN_vkVoidFunction VKAPI_CALL vkGetInstanceProcAddr(VkInstance instance, const char *name) {
    if (!std::strcmp(name, "vkGetInstanceProcAddr")) return (PFN_vkVoidFunction) vkGetInstanceProcAddr;
    if (!std::strcmp(name, "vkCreateInstance")) return (PFN_vkVoidFunction) shimCreateInstance;
    if (instance == VK_NULL_HANDLE) return realGipa(instance, name);
    if (!std::strcmp(name, "vkCreateDevice")) return (PFN_vkVoidFunction) shimCreateDevice;
    if (!std::strcmp(name, "vkGetDeviceProcAddr")) return (PFN_vkVoidFunction) vkGetDeviceProcAddr;
    if (!std::strcmp(name, "vkQueuePresentKHR")) return (PFN_vkVoidFunction) countGamePresent;
    return winfg_GetInstanceProcAddr(instance, name);
}

EXPORT VKAPI_ATTR PFN_vkVoidFunction VKAPI_CALL vkGetDeviceProcAddr(VkDevice device, const char *name) {
    PFN_vkVoidFunction function = winfg_GetDeviceProcAddr(device, name);
    if (function && !std::strcmp(name, "vkQueuePresentKHR")) return (PFN_vkVoidFunction) countGamePresent;
    return function;
}
