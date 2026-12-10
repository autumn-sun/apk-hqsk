# The supplied AARs also carry consumer rules. Keep the adapter entry points found by reflection.
-keep class com.bytedance.msdk.adapter.** { *; }
-keep class com.bytedance.sdk.openadsdk.** { *; }
-keep class com.bytedance.msdk.api.** { *; }
-keep class com.qq.e.** { *; }
-dontwarn com.qq.e.**
