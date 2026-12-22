plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.aegis.shield"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.aegis.shield"
        minSdk = 26
        targetSdk = 34
        versionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 10
        versionName = "3.0." + ((project.findProperty("versionCode") as String?) ?: "0")
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // Permanent signing key: from signing/keystore.properties (local) or from environment variables (CI).
    val ksProps = java.util.Properties()
    val ksPropsFile = rootProject.file("signing/keystore.properties")
    if (ksPropsFile.exists()) {
        ksPropsFile.inputStream().use { stream -> ksProps.load(stream) }
    }
    signingConfigs {
        create("release") {
            val path = System.getenv("KEYSTORE_FILE") ?: ksProps.getProperty("storeFile")
            if (path != null) {
                val f = rootProject.file(path)
                if (f.exists()) {
                    storeFile = f
                    storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ksProps.getProperty("storePassword")
                    keyAlias = System.getenv("KEY_ALIAS") ?: ksProps.getProperty("keyAlias")
                    keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD") ?: ksProps.getProperty("keyPassword")
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            isMinifyEnabled = false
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
        aidl = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
}
