import java.io.File
import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.masah"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.masah"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.8.0")
}

// ينزّل ملفات لغات الـ OCR مرة واحدة وقت البناء
val tessDir: File = file("src/main/assets/tessdata")
val downloadTessdata = tasks.register("downloadTessdata") {
    doLast {
        tessDir.mkdirs()
        listOf("ara", "eng").forEach { lang ->
            val out = File(tessDir, "$lang.traineddata")
            if (!out.exists()) {
                val tmp = File(tessDir, "$lang.part")
                URI("https://github.com/tesseract-ocr/tessdata_fast/raw/main/$lang.traineddata")
                    .toURL().openStream().use { input ->
                        tmp.outputStream().use { input.copyTo(it) }
                    }
                check(tmp.renameTo(out)) { "Could not save $lang.traineddata" }
            }
        }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(downloadTessdata) }
