#define _GNU_SOURCE

#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>

#define LOG_TAG "MpvxAndroidCompat"

typedef int (*fdsan_set_error_level_fn)(int error_level);

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)vm;
    (void)reserved;

    dlerror();
    fdsan_set_error_level_fn set_error_level =
        (fdsan_set_error_level_fn)dlsym(RTLD_DEFAULT, "android_fdsan_set_error_level");
    const char *error = dlerror();
    if (error != NULL || set_error_level == NULL) {
        __android_log_print(
            ANDROID_LOG_WARN,
            LOG_TAG,
            "android_fdsan_set_error_level unavailable: %s",
            error != NULL ? error : "null"
        );
        return JNI_VERSION_1_6;
    }

    /* Keep fdsan enabled in WARN_ONCE (1) mode instead of disabling globally (0),
     * so real double-close / FD-ownership bugs in libmpv/Media3/SQLite stay visible in logs. */
    int previous = set_error_level(1);
    __android_log_print(
        ANDROID_LOG_INFO,
        LOG_TAG,
        "Configured fdsan to WARN_ONCE (1) (previous=%d)",
        previous
    );
    return JNI_VERSION_1_6;
}
