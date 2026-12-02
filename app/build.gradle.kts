import java.util.Properties

plugins {
    id("com.android.application")
}

val signingProperties = rootProject.file("keystore.properties")

android {
    namespace = "dev.local.cardot"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "dev.local.cardot"
        minSdk = 23
        targetSdk = 28
        versionCode = 4
        versionName = "2.3"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    buildFeatures {
        buildConfig = true
    }
    lint {
        // This APK is sideloaded onto the head unit; keep its existing target behavior.
        disable += "ExpiredTargetSdkVersion"
    }

    if (signingProperties.isFile) {
        val values = Properties().apply { signingProperties.inputStream().use { load(it) } }
        val existingKey = signingConfigs.create("carDot") {
            storeFile = rootProject.file(values.getProperty("storeFile"))
            storePassword = values.getProperty("storePassword")
            keyAlias = values.getProperty("keyAlias")
            keyPassword = values.getProperty("keyPassword")
            enableV3Signing = true
            enableV4Signing = true
        }
        buildTypes.getByName("debug").signingConfig = existingKey
        buildTypes.getByName("release").signingConfig = existingKey
    }
}

// Keep the APK location used by the original build.sh.
val releaseApk = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
val releaseSignature = layout.buildDirectory.file("outputs/apk/release/app-release.apk.idsig")
val exportedApk = rootProject.layout.buildDirectory.file("car-dot-${android.defaultConfig.versionName}.apk")
val exportedSignature = exportedApk.map { it.asFile.resolveSibling(it.asFile.name + ".idsig") }
tasks.register("exportApk") {
    dependsOn("assembleRelease")
    inputs.files(releaseApk, releaseSignature)
    outputs.files(exportedApk, exportedSignature)
    doLast {
        val destination = exportedApk.get().asFile
        destination.parentFile.mkdirs()
        releaseSignature.get().asFile.copyTo(exportedSignature.get(), overwrite = true)
        releaseApk.get().asFile.copyTo(destination, overwrite = true)
        logger.lifecycle(destination.absolutePath)
    }
}
