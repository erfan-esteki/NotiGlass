# Keep Android manifest-registered components instantiated by the OS
-keep class com.notiglass.app.service.NotiGlassListenerService {
    public <init>();
}
-keep class com.notiglass.app.service.ListenerHealthJobService {
    public <init>();
}
-keep class com.notiglass.app.service.BootReceiver {
    public <init>();
}

# Keep AndroidViewModel constructor invoked via reflection by ViewModelProvider
-keepclassmembers class com.notiglass.app.ui.MainViewModel {
    public <init>(android.app.Application);
}

# Strip verbose/debug logs in release builds (defense-in-depth; no private content is ever logged)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
