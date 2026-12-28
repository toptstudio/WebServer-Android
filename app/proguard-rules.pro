-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

-keep class studio.topt.webserver.GlobalVars { *; }
-keep class studio.topt.webserver.ui.MainActivity { *; }
-keep class studio.topt.webserver.ui.SettingsActivity { *; }
-keep class studio.topt.webserver.cloudflare.CloudflareSetupActivity { *; }
-keep class studio.topt.webserver.receiver.MainReceiver { *; }
-keep class studio.topt.webserver.receiver.NotificationActionReceiver { *; }
-keep class studio.topt.webserver.server.ServerService { *; }
-keep class studio.topt.webserver.server.DiscoveryService { *; }
-keep class studio.topt.webserver.ui.IconTextButton { *; }
-keep class studio.topt.webserver.ui.SingleLineTextView { *; }
-keep class studio.topt.webserver.ui.SingleLineTextView2 { *; }
-keep class androidx.documentfile.provider.** { *; }
-dontwarn androidx.annotation.**

-keepclassmembers class * extends android.app.Activity { public void *(android.view.View); }
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
-printusage app/gen/removed-code.txt
-printmapping app/gen/mapping.txt
