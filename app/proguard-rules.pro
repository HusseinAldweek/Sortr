# Room, Hilt, Coil and kotlinx.serialization ship their own consumer rules.

# Progress notes for debugging stay out of the release app; warnings and errors are kept.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
