-dontwarn org.bouncycastle.jsse.BCSSLParameters
-dontwarn org.bouncycastle.jsse.BCSSLSocket
-dontwarn org.bouncycastle.jsse.provider.BouncyCastleJsseProvider
-dontwarn org.conscrypt.Conscrypt$Version
-dontwarn org.conscrypt.Conscrypt
-dontwarn org.conscrypt.ConscryptHostnameVerifier
-dontwarn org.openjsse.javax.net.ssl.SSLParameters
-dontwarn org.openjsse.javax.net.ssl.SSLSocket
-dontwarn org.openjsse.net.ssl.OpenJSSE
-dontwarn java.beans.Introspector
-dontwarn java.beans.VetoableChangeListener
-dontwarn java.beans.VetoableChangeSupport
-dontwarn java.beans.BeanInfo
-dontwarn java.beans.IntrospectionException
-dontwarn java.beans.PropertyDescriptor

# Commons Compress references the optional Zstandard backend; ZIP metadata uses XZ.
-dontwarn com.github.luben.zstd.ZstdInputStream

# Keep ini4j Service Provider Interface
-keep,allowobfuscation,allowoptimization class org.ini4j.spi.** { *; }

# Kotlin
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void check*(...);
    public static void throw*(...);
}

# Keep JNI methods registered dynamically via JNI_OnLoad even when unreferenced
-keep class me.bmax.apatch.Natives { native <methods>; }
-keep class me.bmax.apatch.Natives$Profile { *; }
-keep class me.bmax.apatch.Natives$KPMCtlRes { *; }
-keep class me.bmax.apatch.magica.AppZygotePreload { native <methods>; }

# serialization
-keep @kotlinx.serialization.Serializable class * { *; }

-repackageclasses
-allowaccessmodification
-overloadaggressively
-renamesourcefileattribute SourceFile

# APatchCli.refresh() resets libsu's MainShell singleton fields via reflection.
-keepclassmembers class com.topjohnwu.superuser.internal.MainShell {
    private static com.topjohnwu.superuser.internal.ShellImpl[] mainShell;
    private static boolean isInitMain;
    private static com.topjohnwu.superuser.internal.BuilderImpl mainBuilder;
}
