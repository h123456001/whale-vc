#include <jni.h>

#include <sched.h>
#include <sys/types.h>

extern "C" JNIEXPORT jboolean JNICALL
Java_com_rvc_app_nativeengine_AndroidCpuPin_nativePinThread(
    JNIEnv* env, jobject, jint thread_id, jintArray core_ids) {
    if (thread_id <= 0 || core_ids == nullptr) return JNI_FALSE;
    const jsize count = env->GetArrayLength(core_ids);
    if (count <= 0) return JNI_FALSE;

    cpu_set_t mask;
    CPU_ZERO(&mask);
    jboolean pinned = JNI_FALSE;
    for (jsize index = 0; index < count; ++index) {
        jint cpu = -1;
        env->GetIntArrayRegion(core_ids, index, 1, &cpu);
        if (env->ExceptionCheck()) return JNI_FALSE;
        if (cpu >= 0 && cpu < CPU_SETSIZE) {
            CPU_SET(static_cast<unsigned int>(cpu), &mask);
            pinned = JNI_TRUE;
        }
    }
    if (pinned != JNI_TRUE) return JNI_FALSE;
    return sched_setaffinity(static_cast<pid_t>(thread_id), sizeof(mask), &mask) == 0
        ? JNI_TRUE : JNI_FALSE;
}
