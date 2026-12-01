package com.yet1other.bit.vault

import com.yet1other.bit.common.bytes.hexToBytes
import com.yet1other.bit.common.bytes.toHex
import com.yet1other.bit.crypto.Ed25519
import com.yet1other.bit.crypto.KeyPair
import com.yet1other.bit.crypto.X25519
import kotlinx.coroutines.CancellationException

/**
 * [KeyVault] over a [SecretStore]. A read that throws is [KeyVaultResult.Unavailable], never Absent. Both private
 * keys live in one entry, so a crash can never leave half an identity. New keys come from the crypto provider's
 * secure random.
 */
class DefaultKeyVault(private val store: SecretStore) : KeyVault {

    override suspend fun identity(): KeyVaultResult<IdentityKeys> {
        val stored = try {
            store.get(IDENTITY_KEY)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return KeyVaultResult.Unavailable
        }
        if (stored.isNullOrEmpty()) return KeyVaultResult.Absent
        return runCatching {
            val bytes = stored.hexToBytes()
            require(bytes.size == 2 * KeyPair.KEY_SIZE)
            IdentityKeys(
                noiseStatic = X25519.keyPair(bytes.copyOfRange(0, KeyPair.KEY_SIZE)),
                signing = Ed25519.keyPair(bytes.copyOfRange(KeyPair.KEY_SIZE, 2 * KeyPair.KEY_SIZE)),
            )
        }.fold(onSuccess = { KeyVaultResult.Present(it) }, onFailure = { KeyVaultResult.Failed("stored identity unreadable") })
    }

    override suspend fun createIdentity(): KeyVaultResult<IdentityKeys> {
        when (val current = identity()) {
            KeyVaultResult.Absent -> Unit
            is KeyVaultResult.Present -> return KeyVaultResult.Failed("identity exists")
            else -> return current
        }
        val keys = IdentityKeys(noiseStatic = X25519.generate(), signing = Ed25519.generate())
        return try {
            store.put(IDENTITY_KEY, (keys.noiseStatic.privateKey + keys.signing.privateKey).toHex())
            KeyVaultResult.Present(keys)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KeyVaultResult.Failed("write failed")
        }
    }

    private companion object {
        /** M2 identity (ADR-029). The M1 entry "identity.peer_id" is ignored: test phones reset at M2 (ADR-027). */
        const val IDENTITY_KEY = "identity.keys.v2"
    }
}
