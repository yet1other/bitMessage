// KeyVault over KSafe (ADR-005): identity keys and, later, every other secret. Never the database.
plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
    alias(libs.plugins.metro)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            api(projects.core.crypto)
            implementation(libs.ksafe)
        }
    }
}
