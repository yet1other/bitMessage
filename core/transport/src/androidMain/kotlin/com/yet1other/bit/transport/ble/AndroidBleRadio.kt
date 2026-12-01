package com.yet1other.bit.transport.ble

import android.content.Context
import com.yet1other.bit.transport.radio.BleRadio
import dev.bluefalcon.engine.android.AndroidEngine
import dev.bluefalcon.peripheral.android.createBlueFalconPeripheral
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The process-wide radio of the Android app (provided by `AndroidAppGraph`). */
fun androidBleRadio(context: Context): BleRadio {
    val app = context.applicationContext
    return BlueFalconRadio(
        engine = AndroidEngine(app),
        peripheral = createBlueFalconPeripheral(app),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        engineDiscoversOnConnect = true, // AndroidEngine's autoDiscoverAllServicesAndCharacteristics (default)
    )
}
