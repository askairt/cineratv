import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
}

// Defaults come from the root gradle.properties so :app and :receiver stay in
// sync. Release CI overrides them with -PversionName / -PversionCode.
val defaultVersionCode = (project.findProperty("cineratv.versionCode") as String?)?.toIntOrNull()
  ?: error("cineratv.versionCode is missing from gradle.properties")
val defaultVersionName = (project.findProperty("cineratv.versionName") as String?)
  ?: error("cineratv.versionName is missing from gradle.properties")

// AGP's splits DSL is project-wide and AGP 9 forbids ABI splits together with
// bundle packaging in one invocation ("Multiple shrunk-resources files found").
// Enable ABI splits only for release APK assembly without a bundle task, so:
//   :app:assembleRelease ...            -> per-ABI APKs + universal APK
//   :app:bundleRelease / ...bundleRelease -> single AAB
//   :app:assembleDebug ...              -> single app-debug.apk (CI/debug copy)
val releaseTasks = gradle.startParameter.taskNames
val assembleReleaseRequested = releaseTasks.any {
  it.contains("assemble", ignoreCase = true) && it.contains("release", ignoreCase = true)
}
val bundleRequested = releaseTasks.any { it.contains("bundle", ignoreCase = true) }
val releaseAbiSplitsRequested = assembleReleaseRequested && !bundleRequested

android {
  namespace = "io.github.askairt.cineratv"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "io.github.askairt.cineratv"
    minSdk = 23
    targetSdk = 36
    // YYMMDD-HHMM versionName; versionCode uses (YY-20)MMDDHHMM to stay under Int.MAX_VALUE.
    versionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: defaultVersionCode
    versionName = (project.findProperty("versionName") as String?) ?: defaultVersionName

    // Optional build-time Simkl client_id. Empty by default: users can paste
    // their own free Simkl developer key in Settings > Sync & Accounts.
    val simklClientId = (project.findProperty("SIMKL_CLIENT_ID") as String?)
      ?: System.getenv("SIMKL_CLIENT_ID")
      ?: ""
    buildConfigField("String", "SIMKL_CLIENT_ID", "\"${simklClientId.replace("\"", "\\\"")}\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

  }

  splits {
    abi {
      isEnable = releaseAbiSplitsRequested
      reset()
      include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
      isUniversalApk = true
    }
  }

  // Release signing is opt-in. It resolves from, in priority order:
  //   1. KEYSTORE_PATH / STORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD env vars
  //      (used by GitHub Actions after decoding the KEYSTORE_BASE64 secret);
  //   2. a root-level keystore.properties file (local builds; gitignored).
  // Without either, the release build is left unsigned.
  signingConfigs {
    create("release") {
      val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
      }
      val envPath = System.getenv("KEYSTORE_PATH")
      val propPath = keystoreProps.getProperty("storeFile")
      val resolvedPath = envPath ?: propPath
      if (resolvedPath != null) {
        val f = rootProject.file(resolvedPath)
        if (f.exists()) {
          storeFile = f
          storePassword = System.getenv("STORE_PASSWORD") ?: keystoreProps.getProperty("storePassword")
          keyAlias = System.getenv("KEY_ALIAS") ?: keystoreProps.getProperty("keyAlias") ?: "cineratv"
          keyPassword = System.getenv("KEY_PASSWORD") ?: keystoreProps.getProperty("keyPassword")
        }
      }
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      // Releases are distributed as APKs/AAB from GitHub, not via Play, so the
      // native debug-symbol blob (~23.7 MB compressed under BUNDLE-METADATA) is
      // dead weight in the AAB. Skip stripping/symbol extraction for release.
      ndk {
        debugSymbolLevel = "NONE"
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      val releaseSigning = signingConfigs.getByName("release")
      if (releaseSigning.storeFile != null && releaseSigning.storePassword != null && releaseSigning.keyPassword != null) {
        signingConfig = releaseSigning
      }
    }
    debug {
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
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }

  lint {
    baseline = file("lint-baseline.xml")
    abortOnError = true
  }

  // The vendored extension API drags in JSON/HTML/JS/crypto jars with duplicate
  // META-INF entries. Only the first copy is needed at runtime.
  packaging {
    jniLibs {
      // Bundle NextLib's FFmpeg software video/audio decoder only on arm64-v8a
      // (~5.3 MB uncompressed vs ~22 MB across all 4 ABIs). libtorrent4j keeps all ABIs.
      excludes += setOf(
        "lib/armeabi-v7a/libavcodec.so",
        "lib/armeabi-v7a/libavutil.so",
        "lib/armeabi-v7a/libmedia3ext.so",
        "lib/armeabi-v7a/libswresample.so",
        "lib/armeabi-v7a/libswscale.so",
        "lib/x86/libavcodec.so",
        "lib/x86/libavutil.so",
        "lib/x86/libmedia3ext.so",
        "lib/x86/libswresample.so",
        "lib/x86/libswscale.so",
        "lib/x86_64/libavcodec.so",
        "lib/x86_64/libavutil.so",
        "lib/x86_64/libmedia3ext.so",
        "lib/x86_64/libswresample.so",
        "lib/x86_64/libswscale.so"
      )
    }
    resources {
      excludes += setOf(
        "META-INF/DEPENDENCIES",
        "META-INF/INDEX.LIST",
        "META-INF/LICENSE*",
        "META-INF/NOTICE*",
        "META-INF/*.kotlin_module",
        "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
        "META-INF/services/javax.annotation.processing.Processor",
        // Rhino ships a JSR-223 engine descriptor; javax.script is unavailable on Android.
        "META-INF/services/javax.script.ScriptEngineFactory"
      )
    }
  }

  androidResources {
    // Rhino and Jackson ship non-code assets that some extractors read.
    noCompress += listOf("json", "js")
  }
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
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
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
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
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.exoplayer.dash)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.common)
  implementation(libs.nextlib.media3ext)
  implementation(libs.libtorrent4j)
  implementation(libs.libtorrent4j.android.arm64)
  implementation(libs.libtorrent4j.android.arm)
  implementation(libs.libtorrent4j.android.x8664)
  implementation(libs.libtorrent4j.android.x86)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(project(":library"))
  implementation(libs.newpipeextractor)
  implementation(project(":cast-protocol"))
  // The CloudStream host-compatibility layer builds its HTTP client from NiceHttp.
  implementation(libs.nicehttp)
  implementation(libs.gson)
  implementation(libs.jsoup)
  implementation(libs.kotlinx.datetime)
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
  testImplementation(libs.mockwebserver)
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

// Copy generated APK to the root project directory after successful debug or release builds
// without altering Gradle's standard build output locations.
val copyDebugApkToRoot by tasks.registering {
  val apkDir = layout.buildDirectory.dir("outputs/apk/debug")
  val rootDirFile = rootProject.layout.projectDirectory.asFile
  doLast {
    val dir = apkDir.get().asFile
    dir.listFiles()?.firstOrNull { it.extension == "apk" }?.let { apk ->
      val target = File(rootDirFile, "CineraTV-debug.apk")
      apk.copyTo(target, overwrite = true)
      logger.lifecycle("Copied debug APK to ${target.absolutePath}")
    }
  }
}

val copyReleaseApkToRoot by tasks.registering {
  val apkDir = layout.buildDirectory.dir("outputs/apk/release")
  val rootDirFile = rootProject.layout.projectDirectory.asFile
  doLast {
    val dir = apkDir.get().asFile
    val apks = dir.listFiles().orEmpty().filter { it.isFile && it.extension == "apk" }
    // ABI splits also produce per-ABI APKs; the root copy is always the
    // universal APK (falling back to the single APK when splits are off).
    val universal = apks.firstOrNull { it.name.startsWith("app-universal-release") }
      ?: apks.firstOrNull { it.name.startsWith("app-release") }
    universal?.let { apk ->
      val target = File(rootDirFile, "CineraTV-release.apk")
      apk.copyTo(target, overwrite = true)
      logger.lifecycle("Copied universal release APK ${apk.name} to ${target.absolutePath}")
    }
  }
}

afterEvaluate {
  tasks.findByName("assembleDebug")?.finalizedBy(copyDebugApkToRoot)
  tasks.findByName("assembleRelease")?.finalizedBy(copyReleaseApkToRoot)
}
