# Retain IPC services and persisted watch protocol types for the first release.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable
-keep class com.example.stressguard.presentation.** { *; }
-keep class com.example.stressguard.transport.** { *; }
