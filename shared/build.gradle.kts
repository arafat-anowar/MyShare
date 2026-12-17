plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    id("java-test-fixtures")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)

    testFixturesImplementation(libs.kotlinx.serialization.json)
    testFixturesImplementation(libs.kotlinx.coroutines.core)
    testFixturesImplementation(libs.ktor.server.core)
    testFixturesImplementation(libs.ktor.server.netty)
    testFixturesImplementation(libs.ktor.server.content.negotiation)
    testFixturesImplementation(libs.ktor.serialization.kotlinx.json)
    testFixturesImplementation(libs.ktor.network.tls.certificates)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
}

tasks.register<JavaExec>("runMockServer") {
    group = "verification"
    description = "Starts the PhotoSync HTTPS mock server for local device testing"
    classpath = sourceSets["testFixtures"].runtimeClasspath
    mainClass.set("com.photosync.shared.mock.MockServerRunnerKt")
}
