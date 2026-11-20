# Preserve readable stack traces for Google Play Console crash deobfuscation
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# WebView JavascriptInterface bridge (must never be obfuscated or stripped)
-keep class com.neosparkx.socialblock.webview.SocialJsBridge { *; }
-keepclassmembers class com.neosparkx.socialblock.webview.SocialJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Room Database, DAOs, and Entities
-keep class com.neosparkx.socialblock.data.db.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Play In-App Updates safety
-keep class com.google.android.play.core.** { *; }
-dontwarn com.google.android.play.core.**

# Keep BroadcastReceivers, Services, Activities, and AppWidgetProviders
-keep class com.neosparkx.socialblock.blocker.** extends android.app.Service { *; }
-keep class com.neosparkx.socialblock.blocker.** extends android.content.BroadcastReceiver { *; }
-keep class com.neosparkx.socialblock.widget.** extends android.appwidget.AppWidgetProvider { *; }
