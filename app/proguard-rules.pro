# Keep Gson data models and serialized field names intact under R8
-keep class cn.edu.szai.schedule.model.** { *; }
-keep class cn.edu.szai.schedule.data.** { *; }
-keep class cn.edu.szai.schedule.update.** { *; }
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses

# Keep WebView JS bridge methods
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep BroadcastReceivers and AppWidgetProviders
-keep class cn.edu.szai.schedule.widget.** { *; }
-keep class cn.edu.szai.schedule.reminder.** { *; }

# Keep Gson TypeToken & reflection
-keep class com.google.gson.** { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Suppress harmless optional warnings from Jsoup
-dontwarn org.jsoup.**
-dontwarn javax.annotation.**
