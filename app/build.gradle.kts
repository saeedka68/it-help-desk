import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import groovy.json.JsonGenerator
import groovy.json.JsonSlurper
import java.time.LocalDate
import java.time.ZoneId

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val resolvedAppVersionCode = providers.gradleProperty("versionCode").orNull?.trim()?.toIntOrNull() ?: 201
val resolvedAppVersionName = providers.gradleProperty("versionName").orNull?.trim()?.takeIf { it.isNotEmpty() } ?: "1.0.101"
val changelogReleaseDateFaProp = providers.gradleProperty("releaseDateFa")
val changelogHeadlineFaProp = providers.gradleProperty("changelogHeadlineFa")

abstract class GenerateChangelogAssetTask : DefaultTask() {
  @get:InputFile
  @get:Optional
  abstract val sourceChangelogFile: RegularFileProperty

  @get:Input
  abstract val targetVersionCode: Property<Int>

  @get:Input
  abstract val targetVersionName: Property<String>

  @get:Input
  @get:Optional
  abstract val releaseDateFaOverride: Property<String>

  @get:Input
  @get:Optional
  abstract val headlineFaOverride: Property<String>

  @get:OutputDirectory
  abstract val outputDir: DirectoryProperty

  @TaskAction
  fun generate() {
    val outDir = outputDir.get().asFile
    outDir.mkdirs()
    val outFile = outDir.resolve("changelog.json")

    val parsedVersions = mutableListOf<Map<String, Any>>()
    val sourceFile = sourceChangelogFile.orNull?.asFile
    if (sourceFile != null && sourceFile.exists()) {
      val raw = sourceFile.readText(Charsets.UTF_8)
      if (raw.isNotBlank()) {
        val parsed = JsonSlurper().parseText(raw)
        if (parsed is Map<*, *>) {
          val versionsRaw = parsed["versions"]
          if (versionsRaw is List<*>) {
            for (item in versionsRaw) {
              if (item is Map<*, *>) {
                val code = (item["versionCode"] as? Number)?.toInt() ?: continue
                val name = item["versionName"]?.toString()?.trim().orEmpty()
                if (code <= 0 || name.isEmpty()) continue
                parsedVersions.add(
                  linkedMapOf(
                    "versionCode" to code,
                    "versionName" to name,
                    "releaseDateFa" to (item["releaseDateFa"]?.toString()?.trim().orEmpty()),
                    "headlineFa" to (item["headlineFa"]?.toString()?.trim().orEmpty()),
                    "features" to toStringList(item["features"]),
                    "improvements" to toStringList(item["improvements"]),
                    "fixes" to toStringList(item["fixes"])
                  )
                )
              }
            }
          }
        }
      }
    }

    val vCode = targetVersionCode.get()
    val vName = targetVersionName.get().trim().ifEmpty { "1.0" }
    val alreadyExists = parsedVersions.any {
      (it["versionCode"] as? Int) == vCode ||
        (it["versionName"] as? String)?.equals(vName, ignoreCase = true) == true
    }

    if (!alreadyExists && vCode > 0) {
      val dateFa = releaseDateFaOverride.orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: currentJalaliDateFa()
      val headline = headlineFaOverride.orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: "انتشار نسخه $vName (کد $vCode)"
      parsedVersions.add(
        0,
        linkedMapOf(
          "versionCode" to vCode,
          "versionName" to vName,
          "releaseDateFa" to dateFa,
          "headlineFa" to headline,
          "features" to listOf(
            "به‌روزرسانی خودکار نسخه $vName با حفظ کامل داده‌ها، یادداشت‌ها و خزانه امن حساب‌ها"
          ),
          "improvements" to listOf(
            "تولید خودکار فهرست تغییرات نسخه و همگام‌سازی با مشخصات ساخت برنامه"
          ),
          "fixes" to listOf(
            "بهبود پایداری، سرعت بارگذاری و سازگاری رابط کاربری در حالت روشن و تیره"
          )
        )
      )
    }

    val sortedVersions = parsedVersions
      .distinctBy { (it["versionCode"] as Int) to (it["versionName"] as String) }
      .sortedWith(
        compareByDescending<Map<String, Any>> { it["versionCode"] as Int }
          .thenByDescending { it["versionName"] as String }
      )

    val generator = JsonGenerator.Options()
      .disableUnicodeEscaping()
      .build()
    val jsonText = generator.toJson(linkedMapOf("versions" to sortedVersions))
    outFile.writeText(jsonText + "\n", Charsets.UTF_8)
  }

  private fun toStringList(value: Any?): List<String> {
    if (value !is List<*>) return emptyList()
    return value.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
  }

  private fun currentJalaliDateFa(): String {
    val today = LocalDate.now(ZoneId.of("Asia/Tehran"))
    val gy = today.year
    val gm = today.monthValue
    val gd = today.dayOfMonth
    val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 355666 + (365 * gy) + Math.floorDiv(gy2 + 3, 4) -
      Math.floorDiv(gy2 + 99, 100) + Math.floorDiv(gy2 + 399, 400) +
      gd + gdm[(gm - 1).coerceIn(0, 11)]
    var jy = -1595 + 33 * Math.floorDiv(days, 12053)
    days = Math.floorMod(days, 12053)
    jy += 4 * Math.floorDiv(days, 1461)
    days = Math.floorMod(days, 1461)
    if (days > 365) {
      jy += Math.floorDiv(days - 1, 365)
      days = Math.floorMod(days - 1, 365)
    }
    val jm = if (days < 186) 1 + Math.floorDiv(days, 31) else 7 + Math.floorDiv(days - 186, 30)
    val jd = 1 + if (days < 186) Math.floorMod(days, 31) else Math.floorMod(days - 186, 30)
    val raw = String.format("%04d/%02d/%02d", jy, jm, jd)
    val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    return buildString(raw.length) {
      for (ch in raw) {
        if (ch in '0'..'9') append(persianDigits[ch - '0']) else append(ch)
      }
    }
  }
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.itcommands.psmenu"
    minSdk = 24
    targetSdk = 36
    versionCode = resolvedAppVersionCode
    versionName = resolvedAppVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

val changelogSourceFile = layout.projectDirectory.file("changelog-releases.json")
val staticAssetsChangelogExists = layout.projectDirectory.file("src/main/assets/changelog.json").asFile.exists()
androidComponents {
  onVariants { variant ->
    if (!staticAssetsChangelogExists) {
      val capName = variant.name.replaceFirstChar { it.uppercase() }
      val generateChangelogTask = tasks.register<GenerateChangelogAssetTask>(
        "generate${capName}ChangelogAsset"
      ) {
        if (changelogSourceFile.asFile.exists()) {
          sourceChangelogFile.set(changelogSourceFile)
        }
        targetVersionCode.set(resolvedAppVersionCode)
        targetVersionName.set(resolvedAppVersionName)
        releaseDateFaOverride.set(changelogReleaseDateFaProp)
        headlineFaOverride.set(changelogHeadlineFaProp)
        outputDir.set(layout.buildDirectory.dir("generated/assets/changelog/${variant.name}"))
      }
      variant.sources.assets?.addGeneratedSourceDirectory(
        generateChangelogTask,
        GenerateChangelogAssetTask::outputDir
      )
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.biometric)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.glance.material3)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.jsch)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}
