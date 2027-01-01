package com.closet.core.data.repository

import com.closet.core.data.TestDatabase
import com.closet.core.data.dao.PieceSummary
import com.closet.core.data.model.ClothingItemEntity
import com.closet.core.data.model.ClothingStatus
import com.closet.core.data.time.FixedAppClock
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import shared.base.result.DataResult

class ClothingRepositoryPiecesTest {
    private val testDb = TestDatabase()
    private val dao = testDb.db.clothingDao()
    private val repo = ClothingRepository(testDb.db, dao, FixedAppClock(Instant.parse("2026-01-15T07:30:00Z"), TimeZone.UTC))

    @AfterTest fun tearDown() = testDb.close()

    private suspend fun wear(id: Long, day: String) = assertIs<DataResult.Success<*>>(
        LogRepository(testDb.db.logDao(), FixedAppClock(Instant.parse("${day}T12:00:00Z"), TimeZone.UTC)).wearItemsToday(listOf(id)),
    )

    @Test fun piecesComeOnceInTheOrderAskedWithTheirLastWear() = runBlocking {
        val tee = dao.insertClothingItem(ClothingItemEntity(name = "Tee"))
        val cap = dao.insertClothingItem(ClothingItemEntity(name = "Cap"))
        wear(tee, "2026-02-03")
        wear(tee, "2026-01-15")

        val pieces = assertIs<DataResult.Success<List<PieceSummary>>>(repo.getPieces(listOf(cap, 999, tee, cap))).data

        assertEquals(listOf(PieceSummary(cap, "Cap", null, null), PieceSummary(tee, "Tee", null, "2026-02-03")), pieces)
    }

    @Test fun theMostWornNameIsOfAPieceStillInUse() = runBlocking {
        assertEquals(null, repo.mostWornName().first())
        dao.insertClothingItem(ClothingItemEntity(name = "Cap"))
        wear(dao.insertClothingItem(ClothingItemEntity(name = "Tee", status = ClothingStatus.Sold)), "2026-01-15")
        assertEquals("Cap", repo.mostWornName().first())
    }
}
