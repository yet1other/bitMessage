// The debug deep links of the device tests (burst, stats). Debug builds only: :androidApp takes it as
// debugImplementation, iOS only with -Pbitmessage.debugTools=true (Xcode Debug). Release builds are checked to
// be free of it (checkReleaseHasNoDebugTools, verifyRelease*HasNoDebugTools). Raw mode (ADR-027) is gone since M2.
plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.messaging)
            implementation(projects.core.common)
        }
    }
}
