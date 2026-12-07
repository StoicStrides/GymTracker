# kotlinx.serialization ships its own consumer rules; backup models are kept explicitly
# so that a future shrinker change can never silently break reading old backups.
-keep @kotlinx.serialization.Serializable class com.stoicstrides.exercitium.** { *; }
-keepclassmembers class com.stoicstrides.exercitium.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
