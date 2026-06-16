// :app — Android 앱(Compose/Hilt). 발령·미션·UI·권한.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.syncalarm.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.syncalarm"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // 서버 주소·OAuth 웹 클라이언트 ID는 gradle.properties 또는 -P로 주입(기본값은 에뮬레이터/미설정).
        val serverBaseUrl = (project.findProperty("syncalarm.serverBaseUrl") as String?) ?: "http://10.0.2.2:8080/"
        val googleClientId = (project.findProperty("syncalarm.googleServerClientId") as String?) ?: ""
        buildConfigField("String", "SERVER_BASE_URL", "\"$serverBaseUrl\"")
        buildConfigField("String", "GOOGLE_SERVER_CLIENT_ID", "\"$googleClientId\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":data"))

    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    // 7a: 사진 미션 카메라
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // 8a: FCM 백업(google-services 플러그인/google-services.json은 사용자 준비물 — 미적용 시 런타임 비활성)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    // 9a: 위치 억제(FusedLocation)
    implementation(libs.play.services.location)
}
