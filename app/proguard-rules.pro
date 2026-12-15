# Project-specific R8 / ProGuard keep rules for release optimization.

# Preserve metadata, annotations, signatures, and inner-class attributes required for
# Kotlin reflection, Moshi, Retrofit, Coroutines, and Room.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keep class kotlin.Metadata { *; }

# Keep enum values() and valueOf() used during JSON/preference deserialization
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep class com.example.ui.theme.ThemeMode { *; }
-keep class com.example.data.local.NavigationDisplayMode { *; }
-keep class com.example.data.local.BackupContainerKind { *; }
-keep class com.example.data.local.BackupRestoreSelection { *; }

# ---------------------------------------------------------------------------
# App Data Models, Entities, Encrypted Backup Models & Sync DTOs
# ---------------------------------------------------------------------------
-keep class com.example.data.remote.** { *; }
-keep class com.example.data.local.**Dto { *; }
-keep class com.example.data.local.**Dto$* { *; }
-keep class com.example.data.local.**Entity { *; }
-keep class com.example.data.local.**Models** { *; }
-keep class com.example.data.local.AppSettings { *; }
-keep class com.example.data.local.FullBackupManager** { *; }
-keep class com.example.data.local.BackupCrypto** { *; }
-keep class com.example.data.local.VaultCrypto** { *; }
-keep class com.example.data.local.TokenCrypto** { *; }
-keep class com.example.data.local.Backup** { *; }
-keep class com.example.data.local.Restored** { *; }
-keep class com.example.data.local.SelectiveSync** { *; }
-keep class com.example.data.local.Vault** { *; }
-keep class com.example.data.local.CatalogSnapshot** { *; }
-keep class com.example.data.local.Snapshot** { *; }
-keep class com.example.data.local.Draft** { *; }
-keep class com.example.data.local.EditorDrafts** { *; }
-keep class com.example.data.local.Note** { *; }
-keep class com.example.data.local.AppChangelog** { *; }
-keep class com.example.data.local.ChecklistAttachment** { *; }
-keep class com.example.data.local.ContractAttachment** { *; }
-keep class com.example.data.local.WorkspaceCsvJsonExchange** { *; }
-keep class com.example.data.local.Project** { *; }
-keep class com.example.data.local.Task** { *; }
-keep class com.example.data.local.BackupProject** { *; }
-keep class com.example.ui.ProjectsTasksViewModel { *; }

# ---------------------------------------------------------------------------
# Moshi Codegen & Reflection Serialization
# ---------------------------------------------------------------------------
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclassmembers @com.squareup.moshi.JsonClass class * {
    <init>(...);
    <fields>;
    <methods>;
}
-keep class com.example.**JsonAdapter {
    public <init>(...);
}
-keep class * implements com.squareup.moshi.JsonAdapter { *; }
-keep class * extends com.squareup.moshi.JsonAdapter {
    public <init>(...);
}
-keep class com.squareup.moshi.** { *; }
-dontwarn com.squareup.moshi.**

# ---------------------------------------------------------------------------
# Kotlinx Serialization / Gson / org.json Support
# ---------------------------------------------------------------------------
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**

-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn kotlinx.serialization.**

-keep class org.json.** { *; }

# ---------------------------------------------------------------------------
# Retrofit & OkHttp
# ---------------------------------------------------------------------------
-keepattributes Exceptions
-keep interface com.example.data.remote.UpdateApi { *; }
-keep interface com.example.data.remote.GitHubSyncApi { *; }
-keepclasseswithmembers,allowshrinking interface * {
    @retrofit2.http.* <methods>;
}
-keepclassmembers,allowshrinking,allowobfuscation class * {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**

# ---------------------------------------------------------------------------
# Room Database & DAOs
# ---------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase$Callback
-keepclassmembers class com.example.data.local.AppDatabase* { *; }
-keep class com.example.data.local.CommandDao* { *; }
-dontwarn androidx.room.**

# ---------------------------------------------------------------------------
# WorkManager Workers & Android Components (Reflection-instantiated)
# ---------------------------------------------------------------------------
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.data.worker.** { *; }
-keep class com.example.data.reminder.** { *; }

# ---------------------------------------------------------------------------
# JSch SSH Client (Heavy Class.forName Crypto / KEX / Cipher Instantiation)
# ---------------------------------------------------------------------------
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
-dontwarn org.ietf.jgss.**
-dontwarn java.beans.**

# ---------------------------------------------------------------------------
# ViewModels & Coroutines
# ---------------------------------------------------------------------------
-keep class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# ---------------------------------------------------------------------------
# Jetpack Glance Home Screen Widget & AppWidgetProvider
# ---------------------------------------------------------------------------
-keep class com.example.MainActivity { *; }
-keep class com.example.R$mipmap { *; }
-keep class com.example.R$drawable { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver {
    public <init>();
}
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
-keep class androidx.glance.appwidget.action.** { *; }
-keep class * extends android.appwidget.AppWidgetProvider {
    public <init>();
}
-keep class com.example.widget.** { *; }
-dontwarn androidx.glance.**
