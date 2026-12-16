// Vendored CloudStream extension API (GPL-3.0). See LICENSE and NOTICE-CloudStream.md.
//
// Source is upstream-derived and must stay close to the original so that .cs3
// extensions link against the exact same binary surface. Only the build script is
// adapted: the JVM and web targets are dropped, leaving the Android target.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
  alias(libs.plugins.android.multiplatform.library)
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.buildkonfig)
}

kotlin {
  applyDefaultHierarchyTemplate()

  android {
    // Must differ from the application namespace, or the generated R class clashes.
    namespace = "com.lagradost.api"

    compileSdk = 36
    minSdk = 23

    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_11)
    }
  }

  compilerOptions {
    freeCompilerArgs.add("-Xexpect-actual-classes")
  }

  sourceSets {
    all {
      languageSettings {
        optIn("com.lagradost.cloudstream3.InternalAPI")
        optIn("com.lagradost.cloudstream3.Prerelease")
      }
    }

    commonMain.dependencies {
      implementation(libs.androidx.annotation)
      implementation(libs.jackson.module.kotlin)
      implementation(libs.jsoup)
      implementation(libs.kotlinx.atomicfu)
      implementation(libs.kotlinx.coroutines.core)
      implementation(libs.kotlinx.datetime)
      implementation(libs.kotlinx.io.core)
      implementation(libs.kotlinx.serialization.json)
      implementation(libs.ksoup)
      implementation(libs.ktor.http)
      implementation(libs.nicehttp)
      implementation(libs.rhino)
      implementation(libs.bundles.cryptography)
    }

    val jvmCommonMain by creating {
      dependsOn(commonMain.get())
      dependencies {
        implementation(libs.kotlin.reflect)
        implementation(libs.newpipeextractor)
      }
    }

    androidMain { dependsOn(jvmCommonMain) }
  }
}

tasks.withType<KotlinJvmCompile> {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_11)
  }
}

buildkonfig {
  packageName = "com.lagradost.api"
  exposeObjectWithName = "BuildConfig"

  defaultConfigs {
    // Metadata providers read these keys at runtime. Cinera ships none, so they are
    // always empty; the fields exist only because the vendored source references them.
    buildConfigField(com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING, "MDL_API_KEY", "")
    buildConfigField(com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING, "TRAKT_CLIENT_ID", "")
  }
}
