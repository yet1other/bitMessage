package com.yet1other.bit.vault

import com.yet1other.bit.common.state.RandomBytes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DefaultKeyVaultTest {

    private class MemoryStore(var locked: Boolean = false) : SecretStore {
        val values = HashMap<String, String>()
        override suspend fun get(key: String): String? {
            check(!locked) { "locked" }
            return values[key]
        }
        override suspend fun put(key: String, value: String) {
            check(!locked) { "locked" }
            values[key] = value
        }
    }

    private val fixed = RandomBytes { size -> ByteArray(size) { (it + 1).toByte() } }

    @Test
    fun anEmptyStoreIsAbsentThenCreateMakesOneIdentity() = runTest {
        val vault = DefaultKeyVault(MemoryStore(), fixed)

        assertEquals(KeyVaultResult.Absent, vault.identity())
        val created = assertIs<KeyVaultResult.Present<IdentityKeys>>(vault.createIdentity())
        val read = assertIs<KeyVaultResult.Present<IdentityKeys>>(vault.identity())

        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), created.value.peerId)
        assertContentEquals(created.value.peerId, read.value.peerId)
        assertIs<KeyVaultResult.Failed>(vault.createIdentity(), "never a second identity")
    }

    @Test
    fun aLockedStoreIsUnavailableAndNothingIsCreated() = runTest {
        val store = MemoryStore(locked = true)
        val vault = DefaultKeyVault(store, fixed)

        assertEquals(KeyVaultResult.Unavailable, vault.identity())
        assertEquals(KeyVaultResult.Unavailable, vault.createIdentity())
        store.locked = false
        assertEquals(KeyVaultResult.Absent, vault.identity())
    }
}
