package com.warshhifdh.app.data.repository

import com.warshhifdh.app.data.local.dao.HifdhDao
import com.warshhifdh.app.data.local.entity.HifdhSessionEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HifdhRepository @Inject constructor(
    private val hifdhDao: HifdhDao
) {
    fun observeSessions(): Flow<List<HifdhSessionEntity>> = hifdhDao.observeSessions()

    suspend fun saveSession(
        targetType: String,
        targetId: Int,
        accuracyPct: Float,
        missedWordIds: List<Int>
    ): Long {
        val entity = HifdhSessionEntity(
            targetType = targetType,
            targetId = targetId,
            accuracyPct = accuracyPct,
            missedWordIds = missedWordIds.joinToString(","),
            timestamp = System.currentTimeMillis()
        )
        return hifdhDao.insertSession(entity)
    }
}
