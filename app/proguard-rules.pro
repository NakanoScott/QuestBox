# Keep Shizuku UserService and AIDL interfaces
-keep class com.questbox.app.data.ShellUserService { *; }
-keep class com.questbox.app.IShellService { *; }
-keep class com.questbox.app.IShellService$** { *; }
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }

# Keep Android hidden/system reflection targets used inside ShellUserService (UID 2000)
-dontwarn android.os.ServiceManager
-dontwarn android.net.wifi.IWifiManager
-dontwarn android.net.wifi.IWifiManager$Stub
-dontwarn android.net.IConnectivityManager
-dontwarn android.net.IConnectivityManager$Stub

# Keep @Keep annotated entrypoints
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# DataStore & Coroutines safety
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
