# Keep Gson models and WebView JS bridge intact
-keep class cn.edu.szai.schedule.model.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
