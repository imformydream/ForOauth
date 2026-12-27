# CoralCode release hardening rules (R8 full mode)
-keep class ai.coralcode.mobile.CoralCodeApp { *; }
-keep class ai.coralcode.mobile.MainActivity { *; }
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-repackageclasses 'c'
-allowaccessmodification
-dontwarn android.**
-dontwarn javax.**

# PDFBox-Android bundled text extraction
-keep,allowobfuscation class * extends com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler { public <init>(...); }
-keep,allowobfuscation class com.tom_roush.pdfbox.pdmodel.documentinterchange.** { *; }
-dontwarn org.bouncycastle.**

-dontwarn com.gemalto.jp2.**
