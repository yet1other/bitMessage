package com.yet1other.bit.database.identity

import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.yet1other.bit.common.AppDispatchers
import com.yet1other.bit.database.AppDatabase
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The `identity` row: written once by onboarding with the nickname (C1). ADR-005: a new identity is created
 * only if both the vault and this table are empty.
 */
interface IdentityDao {
    suspend fun exists(): Boolean

    /** Null before onboarding finished. */
    fun nickname(): Flow<String?>

    suspend fun create(nickname: String, nowMs: Long)

    suspend fun setNickname(nickname: String)
}

@Inject
internal class DefaultIdentityDao(
    private val database: AppDatabase,
    private val dispatchers: AppDispatchers,
) : IdentityDao {
    override suspend fun exists(): Boolean = withContext(dispatchers.io) {
        database.identityQueries.count().awaitAsOne() > 0
    }

    override fun nickname(): Flow<String?> =
        database.identityQueries.nickname().asFlow().mapToOneOrNull(dispatchers.io).map { it?.nickname }

    override suspend fun create(nickname: String, nowMs: Long) = withContext(dispatchers.io) {
        database.identityQueries.insert(nickname, nowMs)
        Unit
    }

    override suspend fun setNickname(nickname: String) = withContext(dispatchers.io) {
        database.identityQueries.setNickname(nickname)
        Unit
    }
}
