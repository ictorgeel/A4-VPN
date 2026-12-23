# libbox is a Go-mobile AAR: native code resolves generated wrapper names and callback methods.
-keep class io.nekohasekai.libbox.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# libbox invokes these Java callback implementations across the JNI boundary.
-keep class com.a4vpn.app.vpn.SingBoxManager { *; }
-keep class com.a4vpn.app.vpn.SingBoxManager$* { *; }
-keep class * implements io.nekohasekai.libbox.CommandServerHandler { *; }
-keep class * implements io.nekohasekai.libbox.PlatformInterface { *; }
