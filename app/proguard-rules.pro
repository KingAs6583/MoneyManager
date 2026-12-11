# Money Manager - ProGuard & R8 Keep Rules

# Preserve line number information for readable release crash stacktraces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip Debug Logging in Release Builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
-assumenosideeffects class com.fidluc.moneymanager.core.utils.AppLogger {
    public static *** d(...);
    public static *** i(...);
    public static *** w(...);
}

# Room SQLite Database, DAOs & Entities
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keepclassmembers class * {
    @androidx.room.Dao *;
    @androidx.room.Entity *;
}
-keep class com.fidluc.moneymanager.data.database.entity.** { *; }
-keep class com.fidluc.moneymanager.data.database.model.** { *; }

# Kotlinx Serialization
-keepattributes *Annotation*, ElementValueAttribute
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.fidluc.moneymanager.feature.tax.engine.TaxProfileModel { *; }
-keep class com.fidluc.moneymanager.feature.tax.engine.TaxBracketModel { *; }
-keep class com.fidluc.moneymanager.feature.tax.engine.AdvanceTaxMilestoneModel { *; }

# Jetpack Compose & Material 3
-keepclassmembers class * extends androidx.compose.ui.node.ModifierNodeElement {
    <fields>;
}
