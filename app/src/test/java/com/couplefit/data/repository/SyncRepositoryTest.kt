package com.couplefit.data.repository

import com.couplefit.data.local.CoupleFitPreferencesDataStore
import com.couplefit.data.local.HealthDailyAggregateEntity
import com.couplefit.data.local.HealthDao
import com.couplefit.data.local.MetricSharingPreferences
import com.couplefit.domain.model.PLACEHOLDER_COUPLE_ID
import com.couplefit.domain.repository.SyncResult
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncRepositoryTest {

    private lateinit var healthDao: HealthDao
    private lateinit var dataStore: CoupleFitPreferencesDataStore
    private lateinit var firestore: FirebaseFirestore
    private lateinit var syncRepository: SyncRepositoryImpl

    private val mockCouplesCol = mockk<CollectionReference>(relaxed = true)
    private val mockCoupleDoc = mockk<DocumentReference>(relaxed = true)
    private val mockDailyCol = mockk<CollectionReference>(relaxed = true)
    private val mockDocRef = mockk<DocumentReference>(relaxed = true)

    @Before
    fun setUp() {
        healthDao = mockk(relaxed = true)
        dataStore = mockk(relaxed = true)
        firestore = mockk(relaxed = true)
        syncRepository = SyncRepositoryImpl(healthDao, dataStore, firestore)

        every { firestore.collection("couples") } returns mockCouplesCol
        every { mockCouplesCol.document(any()) } returns mockCoupleDoc
        every { mockCoupleDoc.collection("daily") } returns mockDailyCol
        every { mockDailyCol.document(any()) } returns mockDocRef

        val successTask = Tasks.forResult<Void>(null)
        every { mockDocRef.set(any(), any<SetOptions>()) } returns successTask
    }

    @Test
    fun `uploadMyDailyAggregate returns Throttled when last sync was less than 15 minutes ago`() = runTest {
        val now = System.currentTimeMillis()
        val recentSync = now - (5 * 60 * 1000L) // 5 minutes ago (< 15 min)
        coEvery { dataStore.getLastSyncTimestamp() } returns recentSync
        coEvery { dataStore.getLastSyncDate() } returns "2026-10-21"

        val result = syncRepository.uploadMyDailyAggregate(
            coupleId = "couple_101",
            myUid = "user_me",
            dateStr = "2026-10-21",
            force = false
        )

        assertEquals(SyncResult.Throttled, result)
        // Verify no Firestore upload occurred
        coVerify(exactly = 0) { mockDocRef.set(any(), any<SetOptions>()) }
    }

    @Test
    fun `uploadMyDailyAggregate is not throttled for a new day even if last sync was minutes ago`() = runTest {
        val now = System.currentTimeMillis()
        coEvery { dataStore.getLastSyncTimestamp() } returns now - (5 * 60 * 1000L) // 23:55 yesterday
        coEvery { dataStore.getLastSyncDate() } returns "2026-10-20"
        coEvery { healthDao.getDailyAggregate("2026-10-21") } returns HealthDailyAggregateEntity(
            dateStr = "2026-10-21",
            totalSteps = 120L,
            totalActiveMinutes = 0L,
            totalCalories = 5L,
            averageHeartRate = 0.0,
            averageOxygenSaturation = 0.0,
            lastUpdatedTimestamp = now
        )
        coEvery { dataStore.getSharingPreferences() } returns MetricSharingPreferences()

        val result = syncRepository.uploadMyDailyAggregate(
            coupleId = "couple_101",
            myUid = "user_me",
            dateStr = "2026-10-21",
            force = false
        )

        assertTrue("First upload of a new day must not be throttled", result is SyncResult.Success)
        coVerify(exactly = 1) { mockDailyCol.document("user_me_2026-10-21") }
        coVerify(exactly = 1) { dataStore.recordLastSync(any(), "2026-10-21") }
    }

    @Test
    fun `uploadMyDailyAggregate executes upload when force is true even if within 15 minutes`() = runTest {
        val now = System.currentTimeMillis()
        val recentSync = now - (2 * 60 * 1000L) // 2 minutes ago
        coEvery { dataStore.getLastSyncTimestamp() } returns recentSync

        coEvery { healthDao.getDailyAggregate("2026-10-21") } returns HealthDailyAggregateEntity(
            dateStr = "2026-10-21",
            totalSteps = 6000L,
            totalActiveMinutes = 30L,
            totalCalories = 250L,
            averageHeartRate = 72.0,
            averageOxygenSaturation = 98.0,
            lastUpdatedTimestamp = now
        )
        coEvery { dataStore.getSharingPreferences() } returns MetricSharingPreferences()

        val result = syncRepository.uploadMyDailyAggregate(
            coupleId = "couple_101",
            myUid = "user_me",
            dateStr = "2026-10-21",
            force = true
        )

        assertTrue(result is SyncResult.Success)
        coVerify(exactly = 1) { mockDocRef.set(any(), any<SetOptions>()) }
        coVerify(exactly = 1) { dataStore.recordLastSync(any(), "2026-10-21") }
    }

    @Test
    fun `uploadMyDailyAggregate strictly filters metrics according to per-metric sharing toggles`() = runTest {
        val now = System.currentTimeMillis()
        val oldSync = now - (20 * 60 * 1000L) // 20 minutes ago (> 15 min)
        coEvery { dataStore.getLastSyncTimestamp() } returns oldSync

        coEvery { healthDao.getDailyAggregate("2026-10-21") } returns HealthDailyAggregateEntity(
            dateStr = "2026-10-21",
            totalSteps = 8500L,
            totalActiveMinutes = 45L,
            totalCalories = 400L,
            averageHeartRate = 76.5,
            averageOxygenSaturation = 97.8,
            lastUpdatedTimestamp = now
        )

        // Custom sharing preferences: ONLY share steps and workouts; HR and SpO2 disabled
        coEvery { dataStore.getSharingPreferences() } returns MetricSharingPreferences(
            shareSteps = true,
            shareWorkouts = true,
            shareCalories = true,
            shareHr = false,  // DISABLED
            shareSpo2 = false // DISABLED
        )

        val payloadSlot = slot<Map<String, Any>>()
        every { mockDocRef.set(capture(payloadSlot), any<SetOptions>()) } returns Tasks.forResult(null)

        val result = syncRepository.uploadMyDailyAggregate(
            coupleId = "couple_xyz",
            myUid = "user_abc",
            dateStr = "2026-10-21",
            force = false
        )

        assertTrue(result is SyncResult.Success)
        val payload = payloadSlot.captured

        assertEquals("user_abc", payload["userId"])
        assertEquals("2026-10-21", payload["dateStr"])
        assertEquals(8500L, payload["steps"])
        assertEquals(45L, payload["activeMinutes"])
        assertEquals(400L, payload["calories"])

        // Strict verification: disabled avgHr and avgSpo2 carry a delete sentinel, never a value
        assertEquals("Heart rate must be deleted when shareHr is false", FieldValue.delete(), payload["avgHr"])
        assertEquals("SpO2 must be deleted when shareSpo2 is false", FieldValue.delete(), payload["avgSpo2"])

        // Verifies target path couples/couple_xyz/daily/user_abc_2026-10-21
        coVerify { mockCouplesCol.document("couple_xyz") }
        coVerify { mockDailyCol.document("user_abc_2026-10-21") }
    }

    @Test
    fun `syncOnAppForeground calls upload with force flag true`() = runTest {
        val now = System.currentTimeMillis()
        val recentSync = now - (1 * 60 * 1000L) // 1 minute ago
        coEvery { dataStore.getLastSyncTimestamp() } returns recentSync

        coEvery { healthDao.getDailyAggregate("2026-10-21") } returns HealthDailyAggregateEntity(
            dateStr = "2026-10-21",
            totalSteps = 3000L,
            totalActiveMinutes = 15L,
            totalCalories = 120L,
            averageHeartRate = 70.0,
            averageOxygenSaturation = 98.0,
            lastUpdatedTimestamp = now
        )
        coEvery { dataStore.getSharingPreferences() } returns MetricSharingPreferences()

        val result = syncRepository.syncOnAppForeground(
            coupleId = "couple_101",
            myUid = "user_me",
            dateStr = "2026-10-21"
        )

        assertTrue("Foreground sync must bypass 15-minute throttle", result is SyncResult.Success)
        coVerify(exactly = 1) { mockDocRef.set(any(), any<SetOptions>()) }
    }

    @Test
    fun `uploadMyDailyAggregate sends delete sentinels for disabled metrics and values for enabled ones`() = runTest {
        val now = System.currentTimeMillis()
        coEvery { dataStore.getLastSyncTimestamp() } returns now - (20 * 60 * 1000L)
        coEvery { healthDao.getDailyAggregate("2026-10-21") } returns HealthDailyAggregateEntity(
            dateStr = "2026-10-21",
            totalSteps = 8500L,
            totalActiveMinutes = 45L,
            totalCalories = 400L,
            averageHeartRate = 76.5,
            averageOxygenSaturation = 97.8,
            lastUpdatedTimestamp = now
        )
        coEvery { dataStore.getSharingPreferences() } returns MetricSharingPreferences(
            shareSteps = false,
            shareWorkouts = false,
            shareCalories = false,
            shareHr = true,
            shareSpo2 = false
        )
        val payloadSlot = slot<Map<String, Any>>()
        every { mockDocRef.set(capture(payloadSlot), any<SetOptions>()) } returns Tasks.forResult(null)

        syncRepository.uploadMyDailyAggregate("couple_xyz", "user_abc", "2026-10-21", force = true)

        val payload = payloadSlot.captured
        assertEquals(FieldValue.delete(), payload["steps"])
        assertEquals(FieldValue.delete(), payload["activeMinutes"])
        assertEquals(FieldValue.delete(), payload["calories"])
        assertEquals(FieldValue.delete(), payload["avgSpo2"])
        assertEquals(76.5, payload["avgHr"])
        assertEquals("user_abc", payload["userId"])
    }

    @Test
    fun `uploadMyDailyAggregate keeps calories while workouts are shared`() = runTest {
        val now = System.currentTimeMillis()
        coEvery { healthDao.getDailyAggregate("2026-10-21") } returns HealthDailyAggregateEntity(
            dateStr = "2026-10-21",
            totalSteps = 100L,
            totalActiveMinutes = 10L,
            totalCalories = 90L,
            lastUpdatedTimestamp = now
        )
        coEvery { dataStore.getSharingPreferences() } returns MetricSharingPreferences(
            shareWorkouts = true,
            shareCalories = false
        )
        val payloadSlot = slot<Map<String, Any>>()
        every { mockDocRef.set(capture(payloadSlot), any<SetOptions>()) } returns Tasks.forResult(null)

        syncRepository.uploadMyDailyAggregate("couple_xyz", "user_abc", "2026-10-21", force = true)

        assertEquals(90L, payloadSlot.captured["calories"])
        assertEquals(10L, payloadSlot.captured["activeMinutes"])
    }

    /** Stubs the doc-id prefix query for user_me and returns the batch used for the deletes. */
    private fun stubOwnDocsQuery(docs: List<DocumentSnapshot>): Pair<Query, WriteBatch> {
        val ordered = mockk<Query>()
        val started = mockk<Query>()
        val bounded = mockk<Query>()
        val snapshot = mockk<QuerySnapshot>()
        every { snapshot.documents } returns docs
        every { mockDailyCol.orderBy(FieldPath.documentId()) } returns ordered
        every { ordered.startAt("user_me_") } returns started
        every { started.endAt("user_me_\uf8ff") } returns bounded
        every { bounded.get() } returns Tasks.forResult(snapshot)
        val batch = mockk<WriteBatch>(relaxed = true)
        every { firestore.batch() } returns batch
        every { batch.commit() } returns Tasks.forResult(null)
        return started to batch
    }

    private fun ownDoc(): Pair<DocumentSnapshot, DocumentReference> {
        val doc = mockk<DocumentSnapshot>()
        val ref = mockk<DocumentReference>()
        every { doc.reference } returns ref
        return doc to ref
    }

    @Test
    fun `revokeSharedMetric deletes the field from docs with the own id prefix`() = runTest {
        val (doc1, ref1) = ownDoc()
        val (doc2, ref2) = ownDoc()
        val (started, batch) = stubOwnDocsQuery(listOf(doc1, doc2))

        syncRepository.revokeSharedMetric("couple_101", "user_me", "avgHr")

        // Prefix bounds on the document id, not the userId field (legacy docs may lack it)
        verify(exactly = 1) { mockDailyCol.orderBy(FieldPath.documentId()) }
        verify(exactly = 1) { started.endAt("user_me_\uf8ff") }
        verify(exactly = 0) { mockDailyCol.whereEqualTo(any<String>(), any()) }
        verify { batch.update(ref1, "avgHr", FieldValue.delete()) }
        verify { batch.update(ref2, "avgHr", FieldValue.delete()) }
        verify(exactly = 2) { batch.update(any<DocumentReference>(), any<String>(), any()) }
        verify(exactly = 1) { batch.commit() }
    }

    @Test
    fun `revokeSharedMetric splits more than 500 docs into two batches`() = runTest {
        val (_, batch) = stubOwnDocsQuery(List(501) { ownDoc().first })

        syncRepository.revokeSharedMetric("couple_101", "user_me", "steps")

        verify(exactly = 501) { batch.update(any<DocumentReference>(), "steps", FieldValue.delete()) }
        verify(exactly = 2) { batch.commit() }
    }

    @Test
    fun `revokeSharedMetric is a no-op without a real couple`() = runTest {
        syncRepository.revokeSharedMetric("", "user_me", "steps")
        syncRepository.revokeSharedMetric(PLACEHOLDER_COUPLE_ID, "user_me", "steps")

        verify(exactly = 0) { firestore.collection(any()) }
        verify(exactly = 0) { firestore.batch() }
    }
}
