# Room：实体与生成的实现类靠反射与注解还原，不能改名或删字段。
-keep class com.tideisle.core.data.db.** { *; }
-keep class com.tideisle.core.data.model.** { *; }

# kotlinx.serialization：保留注解与生成的序列化器。
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.tideisle.** {
    *** Companion;
}
-keepclasseswithmembers class com.tideisle.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# DataStore 用的 Preferences 代理类。
-keep class androidx.datastore.** { *; }
-dontwarn androidx.datastore.**

# Mochi：组件内部按名字取资源与样式，不做混淆改名。
-keep class ui.feice.mochi.** { *; }
-dontwarn ui.feice.mochi.**

# Media3：本应用只用本地文件，缺省的可选模块直接忽略。
-dontwarn androidx.media3.**
-keep class androidx.media3.exoplayer.** { *; }

# Compose 与 Kotlin 元数据，交给各自的 consumer rules。
-dontwarn org.jetbrains.annotations.**
