# Node.js 运行时内嵌：JS 侧按类名/反射访问 com.fongmi.nodejs.*，必须整包保留
-keep class com.fongmi.nodejs.** { * ; }
-keep class fi.iki.elonen.** { * ; }
-dontwarn fi.iki.elonen.**
