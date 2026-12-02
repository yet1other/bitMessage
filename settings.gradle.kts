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
include(":core:crypto")
include(":core:protocol")
// Debug builds only: the device-test deep links; never a dependency of a release build.
include(":core:debugtools")

// Features
include(":feature:root")
include(":feature:chat")
include(":feature:onboarding")

include(":feature:tab:main")
include(":feature:tab:chats")
include(":feature:tab:people")
include(":feature:tab:outbox")
include(":feature:tab:settings")
