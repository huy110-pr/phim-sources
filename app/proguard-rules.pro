# Add project specific ProGuard rules here.
# Keep Gson models (field names used by reflection)
-keep class com.example.mediacatalog.data.SourceModel { *; }
-keep class com.example.mediacatalog.data.SourceResponse { *; }

# Keep Retrofit service interface and annotations
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep interface com.example.mediacatalog.network.ApiService { *; }

# Preserve line numbers for crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
