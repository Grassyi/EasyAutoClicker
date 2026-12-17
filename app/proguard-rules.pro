# Gson 依赖反射访问字段，release 构建时必须保留模型类的字段名与构造函数。
-keep class com.github.grassyi.easyautoclicker.data.model.** { *; }
-keepclassmembers class com.github.grassyi.easyautoclicker.data.model.** { <fields>; }
-keepattributes Signature
-keepattributes *Annotation*
