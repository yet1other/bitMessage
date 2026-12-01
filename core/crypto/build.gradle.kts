// Noise XX and the primitives under it (ADR-004), on cryptography-kotlin: JDK + BouncyCastle on Android,
// CryptoKit on Apple (the CommonCrypto provider lacks X25519, Ed25519 and ChaCha20-Poly1305).
// No I/O, no coroutines: pure functions and the handshake state machine (architecture §1).
plugins {
    alias(libs.plugins.local.kotlin.multiplatform)
}

kotlin {
    compilerOptions {
        optIn.add("dev.whyoleg.cryptography.DelicateCryptographyApi")
    }
    sourceSets {
        commonMain.dependencies {
            api(libs.cryptography.core)
        }
        androidMain.dependencies {
            implementation(libs.cryptography.provider.jdk.bc)
        }
        nativeMain.dependencies {
            implementation(libs.cryptography.provider.cryptokit)
        }
    }
}
