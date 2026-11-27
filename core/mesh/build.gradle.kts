// Mesh packets (architecture §5): header and TLV codecs, fragments, dedup, the 1-hop router of M1.
// Knows nothing about encryption keys or the database; moves packets over :core:transport links.
plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
    alias(libs.plugins.metro)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.transport)
            implementation(projects.core.common)
        }
    }
}
