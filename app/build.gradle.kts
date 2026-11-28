plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.my.firzi.ngefilm"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.my.firzi.ngefilm"
        minSdk = 24
        targetSdk = 34
        versionCode = (project.findProperty("ngefilmVersionCode") as String?)?.toInt() ?: 1
        versionName = (project.findProperty("ngefilmVersionName") as String?) ?: "1.0"
    }

    val keystore = file("ngefilm.keystore")
    val hasKeystore = keystore.exists()

    signingConfigs {
        if (hasKeystore) {
            create("selfsigned") {
                storeFile = keystore
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "ngefilm"
                keyAlias = System.getenv("KEY_ALIAS") ?: "ngefilm"
                keyPassword = System.getenv("KEY_PASSWORD") ?: "ngefilm"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasKeystore) {
                signingConfig = signingConfigs.getByName("selfsigned")
            }
        }
        debug {
            if (hasKeystore) {
                signingConfig = signingConfigs.getByName("selfsigned")
            }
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
        viewBinding = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            it.testLogging {
                events("passed", "failed")
                showStandardStreams = true
            }
        }
    }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.4.1")

    implementation("org.jsoup:jsoup:1.17.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil:2.6.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("org.json:json:20240303")
}
