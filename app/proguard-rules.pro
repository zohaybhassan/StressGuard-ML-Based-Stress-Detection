# Conservative rules for the first production release. Narrow after device testing.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable
-keep,includedescriptorclasses class ai.onnxruntime.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-keep class com.example.stressguard.data.** { *; }
-keep class com.example.stressguard.StressProfile { *; }
-keep class **$$serializer { *; }
-keepclassmembers class * { *** Companion; }
-keep class io.github.jan.supabase.** { *; }
-keep class io.ktor.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class * extends androidx.work.ListenableWorker { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * extends androidx.room.migration.Migration { *; }
# Ktor's optional IntelliJ desktop debugger probe is unavailable on Android.
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
