# M3 R8 keep rules: ORT/JNI registration, reflection, and M1 shell entry points.
-keep class ai.onnxruntime.** { *; }
-keep class com.microsoft.onnxruntime.** { *; }
-keep class com.rvc.app.nativeengine.** { *; }
-keep class com.rvc.app.inject.** { *; }
-keep class rikka.shizuku.** { *; }
-keep class com.rvc.app.pthimport.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.rvc.app.RvcResampler { *; }
-keep class com.rvc.app.RoleManager { *; }
