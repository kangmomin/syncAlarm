// :core — 순수 Kotlin/JVM. android 의존 0. firedAt/occurrence/LWW/미션/math 도메인 + JSON 매퍼.
// JVM 단위테스트로 Windows 골든벡터와 1:1 고정한다.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
}
