plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
}

kotlin {
    android {
        namespace = "com.raaveinm.core.steam"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()
    macosArm64()
    linuxX64()
    mingwX64()

    sourceSets.commonMain.dependencies {
        api(project(":core:model"))
        api(libs.ktor.client.core)
    }
    sourceSets.commonTest.dependencies {
        implementation(libs.kotlin.test)
    }
}
