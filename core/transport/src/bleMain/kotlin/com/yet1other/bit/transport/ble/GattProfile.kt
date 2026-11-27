package com.yet1other.bit.transport.ble

import dev.bluefalcon.core.Uuid

/** The one GATT service of architecture §5.2 (UUIDs fixed here, not in the docs). */
internal object GattProfile {
    val SERVICE: Uuid = Uuid.parse("9c3e1a70-4b2f-4f6e-9d1a-3b7e5c2a0001")

    /** Write without response, centrals → us. */
    val RX: Uuid = Uuid.parse("9c3e1a70-4b2f-4f6e-9d1a-3b7e5c2a0002")

    /** Notify, us → centrals. */
    val TX: Uuid = Uuid.parse("9c3e1a70-4b2f-4f6e-9d1a-3b7e5c2a0003")
}
