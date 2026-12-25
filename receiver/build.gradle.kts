import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
}

// Defaults come from the root gradle.properties so :app and :receiver stay in
// sync. Release CI overrides them with -PreceiverVersionName / -PreceiverVersionCode.
val defaultVersionCode = (project.findProperty("cineratv.versionCode") as String?)?.toIntOrNull()
  ?: error("cineratv.versionCode is missing from gradle.properties")
val defaultVersionName = (project.findProperty("cineratv.versionName") as String?)
  ?: error("cineratv.versionName is missing from gradle.properties")

android {
  namespace = "io.github.askairt.cineratv.receiver"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "io.github.askairt.cineratv.receiver"
    minSdk = 23
    targetSdk = 36
    versionCode = (project.findProperty("receiverVersionCode") as String?)?.toIntOrNull() ?: defaultVersionCode
    versionName = (project.findProperty("receiverVersionName") as String?) ?: defaultVersionName
  }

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
      isMinifyEnabled = true
      isShrinkResources = true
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

  packaging {
    resources {
      excludes += setOf(
        "META-INF/DEPENDENCIES",
        "META-INF/INDEX.LIST",
        "META-INF/LICENSE*",
        "META-INF/NOTICE*",
        "META-INF/*.kotlin_module",
        "META-INF/services/javax.annotation.processing.Processor"
      )
    }
  }

  lint {
    baseline = file("lint-baseline.xml")
    abortOnError = true
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.exoplayer.dash)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.common)
  implementation(libs.java.websocket)
  implementation(project(":cast-protocol"))
  // Java-WebSocket pulls SLF4J 2.x, which references Java 8 library APIs that
  // do not exist on API 23. Its logger usage is basic and works with 1.7.
  implementation(libs.slf4j.api)
  runtimeOnly(libs.slf4j.nop)
  testImplementation(libs.junit)
}

configurations.configureEach {
  resolutionStrategy.force("org.slf4j:slf4j-api:2.0.20")
}

val copyReceiverApkToRoot by tasks.registering {
  val apkDir = layout.buildDirectory.dir("outputs/apk/debug")
  val rootDirFile = rootProject.layout.projectDirectory.asFile
  doLast {
    val dir = apkDir.get().asFile
    dir.listFiles()?.firstOrNull { it.extension == "apk" }?.let { apk ->
      apk.copyTo(File(rootDirFile, "CineraTV-Receiver-debug.apk"), overwrite = true)
    }
  }
}

val copyReceiverReleaseToRoot by tasks.registering {
  val apkDir = layout.buildDirectory.dir("outputs/apk/release")
  val rootDirFile = rootProject.layout.projectDirectory.asFile
  doLast {
    val dir = apkDir.get().asFile
    dir.listFiles()?.firstOrNull { it.extension == "apk" }?.let { apk ->
      apk.copyTo(File(rootDirFile, "CineraTV-Receiver-release.apk"), overwrite = true)
    }
  }
}

afterEvaluate {
  tasks.findByName("assembleDebug")?.finalizedBy(copyReceiverApkToRoot)
  tasks.findByName("assembleRelease")?.finalizedBy(copyReceiverReleaseToRoot)
}
