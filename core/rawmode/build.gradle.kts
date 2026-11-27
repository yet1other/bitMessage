// Raw mode (ADR-027): inner payloads without Noise, packet type 0x1F, and the debug tools of the device tests.
// Debug builds only: :androidApp takes it as debugImplementation, iOS only with -Pbitmessage.rawMode=true
// (Xcode Debug). Release builds are checked to be free of it. Removed in M2.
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
