// The application graph (Metro): every module's bindings meet here, with the platform parts
// (Android Context, database drivers, the BLE radio, the secret store) provided by AndroidAppGraph / NativeAppGraph.
plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
    alias(libs.plugins.metro)
}

// Raw mode (ADR-027) on Apple targets: one Gradle run builds one Xcode configuration, so the session layer is
// chosen here. The Xcode build phase passes -Pbitmessage.rawMode=true for Debug only; a Release build with it
// is refused. Android chooses per build type in :androidApp (debugImplementation).
val rawMode = providers.gradleProperty("bitmessage.rawMode").map(String::toBoolean).getOrElse(false)
val xcodeConfiguration = providers.environmentVariable("CONFIGURATION").orNull
if (rawMode && xcodeConfiguration?.startsWith("Release") == true) {
    throw GradleException("Raw mode (no Noise) must not be built into a Release configuration (ADR-027).")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // What the UI renders and the apps start.
            api(projects.core.domain)
            api(projects.core.messaging)
            api(projects.feature.root)
            api(libs.bundles.decompose)
            // Not exposed: they contribute bindings to the graph, which provides their platform parts.
            implementation(projects.core.common)
            implementation(projects.core.data)
            implementation(projects.core.database)
            implementation(projects.core.transport)
            implementation(projects.core.mesh)
            implementation(projects.core.vault)
        }
        nativeMain {
            kotlin.srcDir(if (rawMode) "src/nativeRawMode/kotlin" else "src/nativeNoRawMode/kotlin")
            if (rawMode) dependencies { implementation(projects.core.rawmode) }
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.sqldelight.driver)
            implementation(libs.mvikotlin)
        }
    }
}
