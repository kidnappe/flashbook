import com.android.build.api.variant.impl.VariantOutputImpl

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersionName = "2.2"
val emptyContent = (project.findProperty("emptyContent") as String?)?.toBoolean() == true

android {
    namespace = "com.flashcard.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.flashcard.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 15
        versionName = appVersionName
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    }
}

androidComponents {
    onVariants { variant ->
        val typeSuffix = if (variant.buildType == "release") "" else "-${variant.buildType}"
        val contentSuffix = if (emptyContent) "-empty" else ""
        val name = "flashbook-$appVersionName$typeSuffix$contentSuffix.apk"
        variant.outputs.forEach { output ->
            (output as? VariantOutputImpl)?.outputFileName?.set(name)
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.core:core-ktx:1.16.0")
    // Jetpack Ink：触控笔低延迟墨迹（湿墨层 + 干墨渲染 + 笔画编解码）
    val inkVersion = "1.0.0"
    implementation("androidx.ink:ink-nativeloader:$inkVersion")
    implementation("androidx.ink:ink-rendering:$inkVersion")
    implementation("androidx.ink:ink-strokes:$inkVersion")
    implementation("androidx.ink:ink-brush:$inkVersion")
    implementation("androidx.ink:ink-authoring-compose:$inkVersion")
    implementation("androidx.ink:ink-storage:$inkVersion")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
