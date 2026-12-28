// Stands in for libvulkan.so: the launcher hands this library to the renderer instead of the real
// loader, and every call passes through Win-FG the way it would if the system had loaded it as a layer.
// (Android doesn't load layers into release apps.)
#include <dlfcn.h>
#include <cstring>
#include <cstdio>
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
    link.pfnNextGetDeviceProcAddr = realGdpa;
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
    return winfg_GetInstanceProcAddr(instance, name);
}

EXPORT VKAPI_ATTR PFN_vkVoidFunction VKAPI_CALL vkGetDeviceProcAddr(VkDevice device, const char *name) {
    return winfg_GetDeviceProcAddr(device, name);
}
