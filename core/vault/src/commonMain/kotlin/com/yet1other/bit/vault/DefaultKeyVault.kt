package com.yet1other.bit.vault

import com.yet1other.bit.common.bytes.hexToBytes
import com.yet1other.bit.common.bytes.toHex
import com.yet1other.bit.common.state.RandomBytes
import kotlinx.coroutines.CancellationException

/** [KeyVault] over a [SecretStore]. A read that throws is [KeyVaultResult.Unavailable], never Absent. */
class DefaultKeyVault(
    private val store: SecretStore,
    private val random: RandomBytes,
) : KeyVault {

    override suspend fun identity(): KeyVaultResult<IdentityKeys> {
        val stored = try {
            store.get(PEER_ID_KEY)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return KeyVaultResult.Unavailable
        }
        if (stored.isNullOrEmpty()) return KeyVaultResult.Absent
        return runCatching { IdentityKeys(stored.hexToBytes()) }
            .fold(onSuccess = { KeyVaultResult.Present(it) }, onFailure = { KeyVaultResult.Failed("stored identity unreadable") })
    }

    override suspend fun createIdentity(): KeyVaultResult<IdentityKeys> {
        when (val current = identity()) {
            KeyVaultResult.Absent -> Unit
            is KeyVaultResult.Present -> return KeyVaultResult.Failed("identity exists")
            else -> return current
        }
        var bytes = random.next(IdentityKeys.PEER_ID_SIZE)
        while (bytes.all { it == 0.toByte() }) bytes = random.next(IdentityKeys.PEER_ID_SIZE)
        return try {
            store.put(PEER_ID_KEY, bytes.toHex())
            KeyVaultResult.Present(IdentityKeys(bytes))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KeyVaultResult.Failed("write failed")
        }
    }

    private companion object {
        const val PEER_ID_KEY = "identity.peer_id"
    }
}
