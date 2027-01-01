@file:Suppress("UnstableApiUsage")

rootProject.name = "PickUsAll"

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google.android")
                includeGroupAndSubgroups("com.google.firebase")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google.android")
                includeGroupAndSubgroups("com.google.firebase")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":androidApp")
include(":bridge:native")
include(":core:application")
include(":core:database")
include(":core:datastore")
include(":core:messaging")
include(":core:model")
include(":core:profile")
include(":core:steam")
include(":desktopApp")
include(":features:impl-webrtc")
include(":features:notification")
include(":presentation:colorpicker")
include(":presentation:designsystem")
include(":presentation:shared")
include(":presentation:webview")
