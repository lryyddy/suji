import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val keystorePropsFile = listOf(
    rootProject.file("../keystore.properties"),
    rootProject.file("keystore.properties")
).firstOrNull { it.exists() }

val keystoreProps = Properties().apply {
    if (keystorePropsFile != null) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.suji.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.suji.app"
        minSdk = 31
        targetSdk = 36
        versionCode = 6
        versionName = "1.0.5"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            val propsFile = keystorePropsFile
                ?: error("Missing keystore.properties at ../keystore.properties or ./keystore.properties")
            val storeFilePath = keystoreProps.getProperty("storeFile")?.trim()
                ?: error("Missing storeFile in ${propsFile.path}")
            val resolvedStoreFile = listOf(
                File(storeFilePath),
                File(propsFile.parentFile, storeFilePath),
                File(propsFile.parentFile, File(storeFilePath).name)
            ).firstOrNull { it.exists() }
                ?: File(propsFile.parentFile, storeFilePath)
            storeFile = resolvedStoreFile
            storePassword = keystoreProps.getProperty("storePassword")?.trim()
                ?: error("Missing storePassword in ${propsFile.path}")
            keyAlias = keystoreProps.getProperty("keyAlias")?.trim()
                ?: error("Missing keyAlias in ${propsFile.path}")
            keyPassword = keystoreProps.getProperty("keyPassword")?.trim()
                ?: error("Missing keyPassword in ${propsFile.path}")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)

    testImplementation("junit:junit:4.13.2")
}
