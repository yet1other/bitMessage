rootProject.name = "BitMessage"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        // Blue Falcon from the developer's fork, published by scripts/blue-falcon-local.sh (ADR-026).
        // Only this group comes from mavenLocal; everything else from the remote repositories.
        exclusiveContent {
            forRepository { mavenLocal() }
            filter { includeGroup("dev.bluefalcon") }
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

// Apps
include(":androidApp")
project(":androidApp").projectDir = file("app/androidApp")

// The application graph (Metro) and the Compose UI shared by Android and iOS
include(":sharedLogic")
project(":sharedLogic").projectDir = file("shared/logic")
include(":sharedUI")
project(":sharedUI").projectDir = file("shared/ui")

// Core
include(":core:common")
include(":core:domain")
include(":core:data")
include(":core:database")
include(":core:resources")
include(":core:transport")
include(":core:mesh")
include(":core:vault")
include(":core:messaging")
include(":core:testing")

// Features
include(":feature:root")
include(":feature:home")
