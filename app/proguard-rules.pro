-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Preserve manifest entry-point names and framework callbacks while allowing R8 to optimize
# method bodies and remove unreferenced members.
-keep,allowoptimization class studio.topt.webserver.GlobalVars {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.ui.MainActivity {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.ui.SettingsActivity {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.cloudflare.CloudflareSetupActivity {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.cloudflare.CloudflareApiTokenGuideActivity {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.receiver.MainReceiver {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.receiver.NotificationActionReceiver {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.cloudflare.CloudflareHostingService {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.server.ServerService {
    public <init>();
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.server.DiscoveryService {
    public <init>();
    *** on*(...);
}

# Preserve custom-view constructors used by Android XML inflation and their framework callbacks.
-keep,allowoptimization class studio.topt.webserver.ui.IconTextButton {
    public <init>(...);
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.ui.SingleLineTextView {
    public <init>(...);
    *** on*(...);
}
-keep,allowoptimization class studio.topt.webserver.ui.SingleLineTextView2 {
    public <init>(...);
    *** on*(...);
}

# Keep only callbacks invoked by Android or XML/WebView reflection.
-keepclassmembers,allowoptimization class * extends android.content.BroadcastReceiver {
    void onReceive(android.content.Context, android.content.Intent);
}
-keepclassmembers,allowoptimization class * extends android.app.Activity {
    public void *(android.view.View);
}
-keepclassmembers,allowoptimization class * {
    @android.webkit.JavascriptInterface <methods>;
}

-dontwarn androidx.annotation.**
-printusage gen/removed-code.txt
-printmapping gen/mapping.txt
