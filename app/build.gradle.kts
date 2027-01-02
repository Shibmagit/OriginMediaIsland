plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseKeystorePath = System.getenv("KEYSTORE_PATH")
val releaseKeystorePassword = System.getenv("KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("KEY_ALIAS")
val releaseKeyPassword = System.getenv("KEY_PASSWORD")
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "io.github.shibmagit.originmediaisland"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.shibmagit.originmediaisland"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "1.0.4-test1"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                storeType = "PKCS12"
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            isDebuggable = true
        }
    }

    flavorDimensions += "spoofTarget"
    productFlavors {
        create("youtubeMusic") {
            dimension = "spoofTarget"
            applicationId = "com.google.android.apps.youtube.music"
            buildConfigField("String", "FLAVOR_DISPLAY_NAME", "\"YouTube Music ID\"")
            buildConfigField("String", "FLAVOR_REGION_TAG", "\"Global/IN W30 Native\"")
            resValue("string", "flavor_label", "YouTube Music ID")
        }
        create("spotify") {
            dimension = "spoofTarget"
            applicationId = "com.spotify.music"
            buildConfigField("String", "FLAVOR_DISPLAY_NAME", "\"Spotify ID\"")
            buildConfigField("String", "FLAVOR_REGION_TAG", "\"Global/IN W30 Native\"")
            resValue("string", "flavor_label", "Spotify ID")
        }
        create("appleMusic") {
            dimension = "spoofTarget"
            applicationId = "com.apple.android.music"
            buildConfigField("String", "FLAVOR_DISPLAY_NAME", "\"Apple Music ID\"")
            buildConfigField("String", "FLAVOR_REGION_TAG", "\"Global Recommended\"")
            resValue("string", "flavor_label", "Apple Music ID")
        }
        create("joox") {
            dimension = "spoofTarget"
            applicationId = "com.tencent.ibg.joox"
            buildConfigField("String", "FLAVOR_DISPLAY_NAME", "\"JOOX ID\"")
            buildConfigField("String", "FLAVOR_REGION_TAG", "\"Global Fallback\"")
            resValue("string", "flavor_label", "JOOX ID")
        }
        create("kugouLite") {
            dimension = "spoofTarget"
            applicationId = "com.kugou.android.lite"
            buildConfigField("String", "FLAVOR_DISPLAY_NAME", "\"Kugou Lite ID\"")
            buildConfigField("String", "FLAVOR_REGION_TAG", "\"Global / CN Fallback\"")
            resValue("string", "flavor_label", "Kugou Lite ID")
        }
        create("luna") {
            dimension = "spoofTarget"
            applicationId = "com.luna.music"
            buildConfigField("String", "FLAVOR_DISPLAY_NAME", "\"Luna Music ID\"")
            buildConfigField("String", "FLAVOR_REGION_TAG", "\"China OriginOS\"")
            resValue("string", "flavor_label", "Luna Music ID")
        }
        create("kuwo") {
            dimension = "spoofTarget"
            applicationId = "cn.kuwo.player"
            buildConfigField("String", "FLAVOR_DISPLAY_NAME", "\"Kuwo Music ID\"")
            buildConfigField("String", "FLAVOR_REGION_TAG", "\"China OriginOS Fallback\"")
            resValue("string", "flavor_label", "Kuwo Music ID")
        }
    }

    applicationVariants.all {
        val variant = this
        variant.outputs.all {
            val output = this as com.android.build.gradle.internal.api.BaseVariantOutputImpl
            val flavor = variant.flavorName
            val buildType = variant.buildType.name
            val suffix = if (buildType == "release") "" else "-$buildType"
            output.outputFileName = "OriginMediaIsland-${flavor}-v${variant.versionName}${suffix}.apk"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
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

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
