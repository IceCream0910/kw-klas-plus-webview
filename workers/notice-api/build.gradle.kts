plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    application
}

kotlin {
    jvmToolchain(21)
}

sourceSets {
    main {
        resources.srcDir("config")
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.java)
    implementation(libs.jsoup)
    implementation(libs.firebase.admin)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.client.mock)
}

application {
    mainClass.set("MainKt")
}

tasks.test {
    useJUnitPlatform()
}
