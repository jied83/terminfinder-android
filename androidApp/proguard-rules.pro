# Libraries (kotlinx.serialization, coroutines, Compose, Ktor, OkHttp, AndroidX) ship their own
# consumer rules, and manifest components are kept by AAPT. Only app-specific rules belong here.

# Keep line numbers so crash reports can be retraced with mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
