# kotlinx.serialization ships its own R8 rules in its jar; nothing here is
# looked up by name. Release builds keep only warnings and errors in the log.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
