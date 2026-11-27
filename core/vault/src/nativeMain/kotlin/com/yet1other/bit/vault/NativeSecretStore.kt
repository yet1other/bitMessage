package com.yet1other.bit.vault

import eu.anifantakis.lib.ksafe.KSafe

/** KSafe's "secrets" store on Apple targets (Keychain, after first unlock, this device only; ADR-005). */
fun nativeSecretStore(): SecretStore = KSafeSecretStore(KSafe(fileName = SECRETS_FILE))
