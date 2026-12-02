plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
}

kotlin {

    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.domain)
            implementation(libs.bundles.decompose)
            implementation(libs.bundles.mvi)
            implementation(libs.bundles.reaktive)
            implementation(libs.koin.core)
        }
    }
}