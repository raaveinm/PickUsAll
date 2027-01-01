plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

kotlin {
    val desktops = listOf(macosArm64(), linuxX64(), mingwX64())
    applyDefaultHierarchyTemplate()
    val desktopNativeMain = sourceSets.create("desktopNativeMain") {
        dependsOn(sourceSets.commonMain.get())
        dependencies {
            implementation(project(":core:profile"))
            implementation(project(":core:steam"))
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.kotlinxJson)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
    }
    val messagingMain = sourceSets.create("messagingMain") {
        dependsOn(desktopNativeMain)
        dependencies {
            implementation(project(":core:messaging"))
            implementation(libs.androidx.room3.runtime)
            implementation(libs.ktor.client.websockets)
        }
    }
    sourceSets {
        macosArm64Main.dependencies { implementation(libs.ktor.client.darwin) }
        linuxX64Main.dependencies { implementation(libs.ktor.client.curl) }
        mingwX64Main.dependencies { implementation(libs.ktor.client.winhttp) }
    }
    desktops.forEach { target ->
        target.compilations.getByName("main").defaultSourceSet.dependsOn(
            if (target.name == "mingwX64") desktopNativeMain else messagingMain
        )
        target.binaries.sharedLib { baseName = "picasso" }
    }
}
