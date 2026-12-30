plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.tideisle.focus"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.tideisle.focus"
        minSdk = 24
        targetSdk = 37
        versionCode = 2
        versionName = "0.0.2"
    }

    signingConfigs {
        create("release") {
            storeFile = file("keystore/tideisle-release.jks")
            storePassword = "tideisle"
            keyAlias = "tideisle"
            keyPassword = "tideisle"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
            )
        }
    }

    lint {
        abortOnError = false
        checkDependencies = true
    }
}

kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(project(":core:audio"))
    implementation(project(":core:sync"))
    implementation(project(":feature:focus"))
    implementation(project(":feature:island"))
    implementation(project(":feature:sound"))
    implementation(project(":feature:stats"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // 媒体通道：白噪音挂进系统媒体会话，通知栏与锁屏才管得住。
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.window)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
