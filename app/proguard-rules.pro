# Alvetak Ledger — Production R8 / ProGuard Rules

# Preserve source file & line numbers for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Room Database, Entities, DAOs & TypeConverters
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * {
    @androidx.room.TypeConverter *;
}

# App Widget Provider
-keep class com.example.widget.GnuCashVoiceWidgetProvider { *; }
-keep class * extends android.appwidget.AppWidgetProvider { *; }

# Keep enum values/valueOf used by Room TypeConverters & JSON/XML serialization
-keepclassmembers enum com.example.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Keep model & Git commit data classes used for JSON serialization
-keep class com.example.model.** { *; }
-keep class com.example.data.git.** { *; }
