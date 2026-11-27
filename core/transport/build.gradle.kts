// BLE links (ADR-003): link frames, the link reducer and owner in commonMain; the Blue Falcon adapter in
// `bleMain`, a source set shared by androidMain and iosMain only, so commonMain and its tests never see Blue Falcon.
plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
    alias(libs.plugins.metro)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(libs.kotlinx.io.core)
        }
        val bleMain = create("bleMain") {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.blueFalcon.core)
                implementation(libs.blueFalcon.peripheral)
            }
        }
        androidMain {
            dependsOn(bleMain)
            dependencies { implementation(libs.blueFalcon.engine.android) }
        }
        iosMain {
            dependsOn(bleMain)
            dependencies { implementation(libs.blueFalcon.engine.ios) }
        }
    }
}
