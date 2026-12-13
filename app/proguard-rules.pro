# Keep Moshi codegen adapters & DTOs used for scholarly_corpus.json & MCP payloads
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class com.example.data.model.** { *; }
-keep class com.example.data.mcp.** { *; }

# Keep kotlinx.serialization serializers used in TurathConnector and Firebase AI JSON tools
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}

# PdfBox Android & FontBox classes for PDF text extraction
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-keep class com.tom_roush.pdfbox.** { *; }

# OkHttp / Retrofit / Conscrypt warnings on Android
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
