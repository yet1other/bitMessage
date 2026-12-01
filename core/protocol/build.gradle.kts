// Noise sessions per peer (architecture §2.4, ADR-004, ADR-029). Never touches the database: peers it
// authenticates are handed to :core:messaging, which stores them.
plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
    alias(libs.plugins.metro)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.mesh)
            api(projects.core.vault)
            implementation(projects.core.crypto)
            implementation(projects.core.common)
        }
    }
}
