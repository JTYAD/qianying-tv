-keep class com.chaquo.python.** { * ; }
# Python 代码按类名反射访问 com.fongmi.chaquo.*，必须整包保留（内置后会被 R8 混淆）
-keep class com.fongmi.chaquo.** { * ; }
-keep class kotlin.jvm.functions.** { * ; }
-keep class kotlin.jvm.internal.FunctionBase { * ; }
-keep class kotlin.reflect.KAnnotatedElement { *; }
-dontwarn org.jetbrains.annotations.NotNull

-keepclassmembers class com.fongmi.chaquo.Platform {
    public android.content.Context getApplication();
}

-keep class com.fongmi.chaquo.CacheException {
    public <init>(com.chaquo.python.PyObject);
    public com.chaquo.python.PyObject error();
}
