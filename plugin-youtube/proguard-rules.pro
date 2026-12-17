# ykwim finds the plugin by class name and calls Main(Map) and call(String, String).
-keep class com.ykwim.yt.Main { public <init>(java.util.Map); public java.lang.String call(java.lang.String, java.lang.String); }

# NewPipe Extractor: Rhino runs YouTube's player JS through reflection.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
-keep class org.schabi.newpipe.extractor.services.youtube.** { *; }
