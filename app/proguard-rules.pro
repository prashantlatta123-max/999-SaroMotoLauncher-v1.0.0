# Keep Gson generic signatures, annotations & data models intact for R8 release shrinking
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
# Keep Gson models intact for release shrinker
-keepattributes *Annotation*
-keep class com.sarotech.motolauncher.data.** { *; }
-keepclassmembers class com.sarotech.motolauncher.data.** { *; }
-keep class * extends android.accessibilityservice.AccessibilityService { *; }
-keep class * extends android.service.notification.NotificationListenerService { *; }
-keep class com.sarotech.motolauncher.services.** { *; }
-dontwarn com.google.gson.**
