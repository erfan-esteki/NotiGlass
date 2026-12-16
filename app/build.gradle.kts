import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
val propVersionCode = (project.findProperty("VERSION_CODE") as? String)?.toIntOrNull()
val propVersionName = project.findProperty("VERSION_NAME") as? String

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.notiglass.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.notiglass.app"
        minSdk = 26
        targetSdk = 36
        versionCode = propVersionCode ?: ciRunNumber?.plus(201) ?: 201
        versionName = propVersionName ?: (ciRunNumber?.let { "2.0.$it" } ?: "2.0.1")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val pathFromProps = keystoreProps.getProperty("storeFile")
            val pathFromEnv = System.getenv("NOTIGLASS_KEYSTORE_FILE")
            val ksPath = pathFromProps ?: pathFromEnv ?: "notiglass-release.jks"
            val ksFile = rootProject.file(ksPath).let { if (it.exists()) it else file(ksPath) }

            val storePwd = keystoreProps.getProperty("storePassword")
                ?: System.getenv("NOTIGLASS_KEYSTORE_PASSWORD")
            val alias = keystoreProps.getProperty("keyAlias")
                ?: System.getenv("NOTIGLASS_KEY_ALIAS")
                ?: "notiglass"
            val keyPwd = keystoreProps.getProperty("keyPassword")
                ?: System.getenv("NOTIGLASS_KEY_PASSWORD")
                ?: storePwd

            if (ksFile.exists() && !storePwd.isNullOrBlank() && !keyPwd.isNullOrBlank()) {
                storeFile = ksFile
                storePassword = storePwd
                keyAlias = alias
                keyPassword = keyPwd
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
