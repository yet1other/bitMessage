package com.yet1other.bit.database.identity

import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.yet1other.bit.common.AppDispatchers
import com.yet1other.bit.database.AppDatabase
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext

/** The `identity` row: ADR-005 creates a new identity only if both the vault and this table are empty. */
interface IdentityDao {
    suspend fun exists(): Boolean

    suspend fun create(nowMs: Long)
}

@Inject
internal class DefaultIdentityDao(
    private val database: AppDatabase,
    private val dispatchers: AppDispatchers,
) : IdentityDao {
    override suspend fun exists(): Boolean = withContext(dispatchers.io) {
        database.identityQueries.count().awaitAsOne() > 0
    }

    override suspend fun create(nowMs: Long) = withContext(dispatchers.io) {
        database.identityQueries.insert(nowMs)
        Unit
    }
}
