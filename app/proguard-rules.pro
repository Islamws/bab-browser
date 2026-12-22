# R8 / ProGuard rules for Bab.
# Minification stays off in app/build.gradle until tested on a physical device;
# these rules prepare the release build for safe R8 shrinking later.

# Keep line numbers and source file names for readable CrashLog stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep WebView JavaScript bridge methods intact.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Keep app BuildConfig fields.
-keep class com.islamws.bab.BuildConfig { *; }

# Keep ZXing QR scanner reflection entry points.
-keep class com.google.zxing.** { *; }
-keep class com.journeyapps.barcodescanner.** { *; }

# Keep junrar (RAR reader) headers/structures intact and silence optional SLF4J/log warnings.
-keep class com.github.junrar.** { *; }
-dontwarn org.slf4j.**
-dontwarn java.beans.**

# WebSettings autosizing is invoked reflectively in MainActivity; keep WebKit classes intact.
-keep class android.webkit.** { *; }
-keep class androidx.webkit.** { *; }
