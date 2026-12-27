//
// Created by maks on 19.06.2023.
//

#define _GNU_SOURCE // we are GNU GPLv3

#include <linux/limits.h>
#include <unistd.h>
#include <stdio.h>
#include <fcntl.h>
#include <stdlib.h>
#include <sched.h>
#include <string.h>
#include <jni.h>
#include <errno.h>

#define FREQ_MAX 64
#define CORE_MAX 64

static unsigned long bigcore_max_freq(int core) {
    char path[PATH_MAX];
    char buffer[FREQ_MAX];
    snprintf(path, PATH_MAX, "/sys/devices/system/cpu/cpu%i/cpufreq/cpuinfo_max_freq", core);
    int fd = open(path, O_RDONLY);
    if (fd == -1) return 0;
    ssize_t count = read(fd, buffer, FREQ_MAX - 1);
    close(fd);
    if (count <= 0) return 0;
    buffer[count] = 0;
    return strtoul(buffer, NULL, 10);
}

/* Restricts the calling thread, and threads it creates afterwards, to the chosen cores */
static void bigcore_set_affinity(const char* mode) {
    unsigned long freqs[CORE_MAX];
    unsigned long highest = 0, lowest = 0;
    long count = sysconf(_SC_NPROCESSORS_CONF);
    if (count > CORE_MAX) count = CORE_MAX;
    int fastest = 0;
    for (int i = 0; i < count; i++) {
        freqs[i] = bigcore_max_freq(i);
        if (freqs[i] == 0) continue;
        if (freqs[i] >= highest) { highest = freqs[i]; fastest = i; }
        if (lowest == 0 || freqs[i] < lowest) lowest = freqs[i];
    }

    //No readable frequencies: any choice would be a guess, leave the affinity alone
    if (highest == 0 && strcmp(mode, "all") != 0) {
        printf("bigcore: CPU frequencies unavailable, %s affinity not applied\n", mode);
        return;
    }

    cpu_set_t set;
    CPU_ZERO(&set);
    if (!strcmp(mode, "fastest")) {
        CPU_SET(fastest, &set);
    } else {
        int big = !strcmp(mode, "big") && highest != lowest;
        for (int i = 0; i < count; i++) {
            if (!big || freqs[i] > lowest) CPU_SET(i, &set);
        }
    }
    if (sched_setaffinity(0, sizeof(set), &set) != 0) {
        printf("bigcore: setting %s affinity failed: %s\n", mode, strerror(errno));
    } else {
        printf("bigcore: applied %s core affinity\n", mode);
    }
}

/* "Fastest core" is for the render thread only, the whole game on one core would crawl */
void bigcore_apply_render_affinity(void) {
    static __thread int applied = 0;
    const char* mode = getenv("POJAV_CORE_AFFINITY");
    if (applied || mode == NULL || strcmp(mode, "fastest") != 0) return;
    applied = 1;
    bigcore_set_affinity(mode);
}

JNIEXPORT void JNICALL
Java_net_kdt_pojavlaunch_utils_JREUtils_applyCoreAffinity(JNIEnv* env, jclass clazz) {
    const char* mode = getenv("POJAV_CORE_AFFINITY");
    if (mode != NULL && strcmp(mode, "fastest") != 0) bigcore_set_affinity(mode);
}
