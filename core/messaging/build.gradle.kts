plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.androidMultiplatformLibrary)
}

kotlin {
    android {
        namespace = "com.raaveinm.core.messaging"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()
    macosArm64()
    linuxX64()

    sourceSets.commonMain.dependencies {
        api(project(":core:model"))
        api(project(":core:database"))
        implementation(project(":core:steam"))
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.ktor.client.websockets)
        api(libs.ktor.client.core)
        implementation(libs.kotlinx.serialization.json)
        implementation(project(":core:profile"))
    }
    sourceSets.commonTest.dependencies {
        implementation(libs.kotlin.test)
    }
}
