package com.yet1other.bit.database.driver

import android.content.Context
import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.yet1other.bit.database.AppDatabase

fun androidDatabaseDriverFactory(context: Context): DatabaseDriverFactory = DatabaseDriverFactory { _ ->
    runCatching { AndroidSqliteDriver(AppDatabase.Schema.synchronous(), context, DATABASE_NAME) }
        .fold(onSuccess = { DriverResult.Ok(it) }, onFailure = { DriverResult.Failed(it) })
}
