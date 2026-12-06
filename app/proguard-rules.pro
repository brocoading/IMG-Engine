-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Kotlinx Serialization
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepattributes *Annotation*
-dontwarn kotlinx.serialization.**

# ML Kit & Play Services
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Hilt / WorkManager
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(...);
}
