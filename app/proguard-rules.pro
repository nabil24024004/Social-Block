-keep class com.neosparkx.socialblock.webview.SocialJsBridge { *; }
-keepclassmembers class com.neosparkx.socialblock.webview.SocialJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.neosparkx.socialblock.data.db.** { *; }
