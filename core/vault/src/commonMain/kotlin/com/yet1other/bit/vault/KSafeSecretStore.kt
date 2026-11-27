package com.yet1other.bit.vault

import eu.anifantakis.lib.ksafe.KSafe

/** [SecretStore] over one KSafe instance. `get()` (not `getDirect()`) so a locked key throws (ADR-005). */
internal class KSafeSecretStore(private val ksafe: KSafe) : SecretStore {
    override suspend fun get(key: String): String? = ksafe.get(key, "").ifEmpty { null }
    override suspend fun put(key: String, value: String) = ksafe.put(key, value)
}

internal const val SECRETS_FILE = "secrets"
