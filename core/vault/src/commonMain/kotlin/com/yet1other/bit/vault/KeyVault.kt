package com.yet1other.bit.vault

/**
 * Secrets of this phone (architecture §2.3, ADR-005). M1 has no keys yet (ADR-027): the identity is the
 * 8-byte `PeerId` alone. M2 adds the Noise and signing keys and derives the `PeerId` from them.
 */
interface KeyVault {
    suspend fun identity(): KeyVaultResult<IdentityKeys>

    /** Only after [identity] returned [KeyVaultResult.Absent] and the database has no identity row. */
    suspend fun createIdentity(): KeyVaultResult<IdentityKeys>
}

class IdentityKeys(val peerId: ByteArray) {
    init {
        require(peerId.size == PEER_ID_SIZE) { "PeerId is 8 bytes" }
    }

    companion object {
        const val PEER_ID_SIZE = 8
    }
}

sealed interface KeyVaultResult<out T> {
    data class Present<T>(val value: T) : KeyVaultResult<T>

    /** The store was read and has no such entry. */
    data object Absent : KeyVaultResult<Nothing>

    /** The device was not unlocked since boot: retry later, never recreate (architecture §3.8). */
    data object Unavailable : KeyVaultResult<Nothing>
    data class Failed(val cause: String) : KeyVaultResult<Nothing>
}

/**
 * The one KSafe store the vault uses (`fileName = "secrets"`). Values are strings. [get] throws when the key
 * material is locked; it never returns a default for a locked entry (KSafe `get()`, not `getDirect()`).
 */
interface SecretStore {
    suspend fun get(key: String): String?
    suspend fun put(key: String, value: String)
}
