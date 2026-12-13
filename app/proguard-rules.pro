# ML Kit builds its components by reflection; the subject segmentation beta breaks when R8 shrinks them.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
