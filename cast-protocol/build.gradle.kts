import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  `java-library`
  id("org.jetbrains.kotlin.jvm")
  alias(libs.plugins.kotlin.serialization)
}

kotlin {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_11)
  }
}

java {
  sourceCompatibility = JavaVersion.VERSION_11
  targetCompatibility = JavaVersion.VERSION_11
}

dependencies {
  api(libs.kotlinx.serialization.json)
  testImplementation(libs.junit)
}
