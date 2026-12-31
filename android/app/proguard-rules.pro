# AskAI Măm / Glimmo – luật R8 (rút gọn + làm rối mã cho bản release).

# Tên các hằng enum được lưu vào prefs/JSON (vd Hero.Style trong nhân vật tự tạo): giữ nguyên tên.
-keepclassmembernames enum com.askai.mam.** { <fields>; }

# TensorFlow Lite gọi qua JNI.
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# Claude SDK (chỉ bản tự cài dùng): đọc/ghi JSON bằng Jackson qua phản chiếu.
-keep class com.anthropic.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-dontwarn com.anthropic.**
-dontwarn com.fasterxml.jackson.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.slf4j.**
-dontwarn kotlin.reflect.jvm.**
-dontwarn java.beans.**
-dontwarn javax.annotation.**
-dontwarn java.lang.reflect.AnnotatedType
-dontwarn java.lang.reflect.AnnotatedParameterizedType
-dontwarn com.github.victools.jsonschema.**
