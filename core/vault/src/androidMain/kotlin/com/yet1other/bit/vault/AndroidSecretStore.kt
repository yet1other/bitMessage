package com.yet1other.bit.vault

import android.content.Context
import eu.anifantakis.lib.ksafe.KSafe

/** KSafe's "secrets" store on Android (Keystore, ADR-005). */
fun androidSecretStore(context: Context): SecretStore =
    KSafeSecretStore(KSafe(context.applicationContext, fileName = SECRETS_FILE))
