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
    runtimeOnly(libs.slf4j.simple)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.client.mock)
}

application {
    mainClass.set("MainKt")
    applicationDefaultJvmArgs = listOf("-XX:MaxRAMPercentage=75")
}

tasks.test {
    useJUnitPlatform()
}
