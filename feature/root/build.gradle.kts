plugins {
    alias(libs.plugins.local.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.feature.onboarding)
            api(projects.feature.home)
            api(projects.feature.chat)
            api(projects.feature.settings)
        }
    }
}
