# Add project specific ProGuard rules here.

# Room
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# SQLCipher
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**

# Core data model is reflected by Room only through generated code; keep names for stable dedup logs.
-keep class com.qsboy.antirecall.core.model.** { *; }

# Gson reflects on parser JSON DTO fields; obfuscation would break bundled parser rules.
-keep class com.qsboy.antirecall.core.parse.ParserConfig$* { *; }

# Gson reflects on backup payload fields; backup/restore must stay compatible across builds.
-keep class com.qsboy.antirecall.backup.BackupPayload { *; }
-keep class com.qsboy.antirecall.backup.BackupPayload$* { *; }
