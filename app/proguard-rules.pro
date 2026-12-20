-keep class com.caelis.app.llama.LlamaBridge { *; }
-keep interface com.caelis.app.llama.TokenCallback { *; }
-keepclasseswithmembernames class * { native <methods>; }

-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.caelis.app.data.** { *; }
-dontwarn org.slf4j.**
