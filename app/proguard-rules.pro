# Weby uses no reflection-based libraries; the default Android + R8 rules are sufficient.
# Keep stack traces readable in crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
