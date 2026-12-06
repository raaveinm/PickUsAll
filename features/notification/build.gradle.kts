import org.gradle.api.tasks.bundling.Zip

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.kotlinx.serialization)
}

kotlin {
    android {
        namespace = "com.raaveinm.features.notification"
        compileSdk = 37
        minSdk = 28
        androidResources.enable = true
        withHostTest {}
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// Ship a compiled UserNotifications bridge; installed apps never need Swift or Xcode.
if (System.getProperty("os.name").startsWith("Mac")) {
    val helperBundle = layout.buildDirectory.dir("nativeUnsigned/PicassoNotifications.app")
    val helperContents: File = helperBundle.get().dir("Contents").asFile
    val helperTarget: String = if (System.getProperty("os.arch") == "aarch64") "arm64-apple-macos11.0" else "x86_64-apple-macos11.0"
    val helperInfo: File = file("native/macos/Info.plist")
    val compileNotificationHelper = tasks.register<Exec>("compileNotificationHelper") {
        inputs.dir("native/macos")
        outputs.dir(helperBundle)
        doFirst {
            helperContents.resolve("MacOS").mkdirs()
            helperInfo.copyTo(helperContents.resolve("Info.plist"), overwrite = true)
        }
        commandLine(
            "/usr/bin/xcrun", "swiftc", "-O", "-target", helperTarget, "-framework", "Cocoa", "-framework", "UserNotifications",
            "native/macos/main.swift", "-o",
            helperBundle.get().file("Contents/MacOS/PicassoNotifications").asFile.absolutePath,
        )
    }
    val signedBundle: File = layout.buildDirectory.dir("native/PicassoNotifications.app").get().asFile
    val unsignedBundle: File = helperBundle.get().asFile
    val signingIdentity: String = providers.gradleProperty("notificationSigningIdentity").getOrElse("-")
    val signNotificationHelper = tasks.register<Exec>("signNotificationHelper") {
        dependsOn(compileNotificationHelper)
        inputs.dir(helperBundle)
        inputs.property("signingIdentity", signingIdentity)
        outputs.dir(signedBundle)
        doFirst {
            signedBundle.deleteRecursively()
            unsignedBundle.copyRecursively(signedBundle, overwrite = true)
        }
        commandLine("/usr/bin/codesign", "--force", "--sign", signingIdentity, "--options", "runtime", signedBundle.absolutePath)
    }
    val packageNotificationHelper = tasks.register<Zip>("packageNotificationHelper") {
        dependsOn(signNotificationHelper)
        from(signedBundle) { into("PicassoNotifications.app") }
        archiveFileName.set("macos-notifications.zip")
        destinationDirectory.set(layout.buildDirectory.dir("generated/notificationResources/notification"))
    }
    kotlin.sourceSets.getByName("jvmMain").resources.srcDir(layout.buildDirectory.dir("generated/notificationResources"))
    tasks.named("jvmProcessResources") { dependsOn(packageNotificationHelper) }
}
