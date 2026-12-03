# Add project specific ProGuard rules here.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# kotlinx-serialization
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.localstudy.assistant.**$$serializer { *; }
-keepclassmembers class com.localstudy.assistant.** { *** Companion; }
-keepclasseswithmembers class com.localstudy.assistant.** { kotlinx.serialization.KSerializer serializer(...); }

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Hilt
-keep class dagger.hilt.** { *; }

# JNI whisper.cpp: los nombres de clase y método forman parte del símbolo nativo.
-keep class com.localstudy.assistant.engine.NativeWhisper { *; }
-keep interface com.localstudy.assistant.engine.WhisperProgressListener { *; }

# PDFBox referencia un decodificador JPEG 2000 opcional que no se incluye.
-dontwarn com.gemalto.jp2.JP2Decoder
