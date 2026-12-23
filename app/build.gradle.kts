import java.util.Properties

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
            plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.enzodscp.valowidget"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.enzodscp.valowidget"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "HENRIK_API_KEY", "\"${localProps.getProperty("HENRIK_API_KEY", "")}\"")
        buildFeatures {
            buildConfig = true
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")
    implementation("androidx.work:work-runtime:2.10.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
    //noinspection UseTomlInstead
    implementation("com.github.bumptech.glide:glide:5.0.10")
    //noinspection UseTomlInstead
    implementation("androidx.room:room-runtime:2.8.5")
    //noinspection UseTomlInstead
    annotationProcessor("androidx.room:room-compiler:2.8.5")
}