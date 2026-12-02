plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
}

kotlin {

    sourceSets {
        commonMain.dependencies {
            implementation(projects.feature.tab.calendar)
            implementation(projects.feature.tab.settings)

            implementation(projects.feature.tab.note.list)
            implementation(projects.feature.tab.note.createEdit.main)

            implementation(projects.core.common)
            implementation(projects.core.domain)
            implementation(libs.bundles.decompose)
            implementation(libs.bundles.reaktive)
            implementation(libs.koin.core)
        }
    }
}