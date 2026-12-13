# What the engine's native library finds by name (hide-android/src/lib.rs): the failure it throws,
# and the system decoder it calls back with what that decoder returns.
-keep class uk.hideapp.hide.core.EngineFailure { <init>(java.lang.String); }
-keep class uk.hideapp.hide.core.SystemImageDecoder {
    long size(java.nio.ByteBuffer);
    uk.hideapp.hide.core.DecodedImage decode(java.nio.ByteBuffer, int);
}
-keep class uk.hideapp.hide.core.DecodedImage { int width; int height; byte[] rgba; }
