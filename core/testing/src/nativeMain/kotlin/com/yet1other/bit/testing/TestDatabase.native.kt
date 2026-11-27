package com.yet1other.bit.testing

import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.driver.native.inMemoryDriver
import com.yet1other.bit.database.AppDatabase
import com.yet1other.bit.database.driver.DatabaseDriverFactory
import com.yet1other.bit.database.driver.DriverResult

actual fun inMemoryDatabaseDriverFactory(): DatabaseDriverFactory = DatabaseDriverFactory {
    DriverResult.Ok(inMemoryDriver(AppDatabase.Schema.synchronous()))
}
