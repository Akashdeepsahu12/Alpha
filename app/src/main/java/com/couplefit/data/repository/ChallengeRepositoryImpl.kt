package com.couplefit.data.repository

import com.couplefit.data.local.CoupleChallengeEntity
import com.couplefit.data.local.HealthDao
import com.couplefit.domain.model.ChallengeScoring
import com.couplefit.domain.repository.ChallengeRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChallengeRepositoryImpl @Inject constructor(
    private val healthDao: HealthDao,
    private val firestore: FirebaseFirestore
) : ChallengeRepository {

    private val repositoryScope = CoroutineScope(Dispatchers.IO)

    override fun getChallengesFlow(coupleId: String): Flow<List<CoupleChallengeEntity>> {
        return healthDao.getChallengesFlow(coupleId)
    }

    override fun getActiveChallengesFlow(coupleId: String): Flow<List<CoupleChallengeEntity>> {
        return healthDao.getActiveChallengesFlow(coupleId)
    }

    override fun listenToCoupleChallenges(
        coupleId: String,
        myUid: String,
        partnerUid: String
    ): Flow<List<CoupleChallengeEntity>> = callbackFlow {
        val coupleRef = firestore.collection("couples").document(coupleId)

        // Without Cloud Functions (Spark plan) nobody writes `progress`, so it is scored here from
        // the couple's daily aggregates. Both listeners call publish() on the main thread.
        var challengeDocs: List<DocumentSnapshot> = emptyList()
        var days: List<ChallengeScoring.Day> = emptyList()

        fun publish() {
            val today = LocalDate.now().toString()
            val entities = challengeDocs.mapNotNull { doc -> toEntity(doc, coupleId, myUid, partnerUid, days, today) }
            repositoryScope.launch {
                healthDao.insertChallenges(entities)
                Timber.d("Cached ${entities.size} couple challenges to Room for couple $coupleId")
            }
        }

        val challengeRegistration = coupleRef.collection("challenges").addSnapshotListener { snapshot, error ->
            if (error != null) {
                Timber.w(error, "Error listening to challenges in couple $coupleId")
                return@addSnapshotListener
            }
            challengeDocs = snapshot?.documents.orEmpty()
            publish()
        }

        val dailyRegistration = coupleRef.collection("daily").addSnapshotListener { snapshot, error ->
            if (error != null) {
                Timber.w(error, "Error listening to daily aggregates in couple $coupleId")
                return@addSnapshotListener
            }
            days = snapshot?.documents.orEmpty().map { d ->
                ChallengeScoring.Day(
                    uid = d.getString("userId") ?: d.id.substringBefore('_'),
                    date = d.getString("dateStr") ?: d.id.substringAfter('_'),
                    steps = (d.get("steps") as? Number)?.toLong() ?: 0L,
                    activeMinutes = (d.get("activeMinutes") as? Number)?.toLong() ?: 0L
                )
            }
            if (challengeDocs.isNotEmpty()) publish()
        }

        // Emit from Room Single Source of Truth
        val job = launch {
            healthDao.getChallengesFlow(coupleId).collect { challenges ->
                trySend(challenges)
            }
        }

        awaitClose {
            challengeRegistration.remove()
            dailyRegistration.remove()
            job.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun toEntity(
        doc: DocumentSnapshot,
        coupleId: String,
        myUid: String,
        partnerUid: String,
        days: List<ChallengeScoring.Day>,
        today: String
    ): CoupleChallengeEntity? {
        val data = doc.data ?: return null
        val type = data["type"] as? String ?: "STEPS_RACE"
        val goal = (data["goal"] as? Number)?.toLong() ?: ((data["targetValue"] as? Number)?.toLong() ?: 50000L)
        val start = data["start"] as? String ?: (data["startDate"] as? String ?: "")
        val end = data["end"] as? String ?: (data["endDate"] as? String ?: "")
        val serverStatus = data["status"] as? String ?: "ACTIVE"
        val serverProgress = (data["progress"] as? Map<*, *>) ?: emptyMap<String, Any>()
        val score = ChallengeScoring.score(type, goal, start, end, myUid, partnerUid, days, today)
        // A server verdict (Blaze) wins; otherwise the local score decides completion.
        val serverDone = serverStatus == "COMPLETED"
        return CoupleChallengeEntity(
            id = doc.id,
            coupleId = coupleId,
            type = type,
            goal = goal,
            start = start,
            end = end,
            status = if (serverDone || score.completed) "COMPLETED" else serverStatus,
            myProgress = maxOf(score.mine, (serverProgress[myUid] as? Number)?.toLong() ?: 0L),
            partnerProgress = maxOf(score.partner, (serverProgress[partnerUid] as? Number)?.toLong() ?: 0L),
            winnerUserId = if (serverDone) data["winnerUserId"] as? String else score.winnerUid,
            completedAt = (data["completedAt"] as? com.google.firebase.Timestamp)?.toDate()?.time,
            lastUpdated = System.currentTimeMillis()
        )
    }

    override suspend fun createChallenge(
        coupleId: String,
        type: String,
        goal: Long,
        start: String,
        end: String,
        creatorUid: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val challengeRef = firestore.collection("couples")
                .document(coupleId)
                .collection("challenges")
                .document()

            val payload = mapOf(
                "id" to challengeRef.id,
                "coupleId" to coupleId,
                "type" to type,
                "goal" to goal,
                "targetValue" to goal,
                "start" to start,
                "end" to end,
                "status" to "ACTIVE",
                "createdBy" to creatorUid,
                "progress" to mapOf(
                    creatorUid to 0L
                ),
                "winnerUserId" to null,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )

            challengeRef.set(payload).await()
            Timber.d("Created challenge ${challengeRef.id} in couple $coupleId")
            Result.success(challengeRef.id)
        } catch (e: Exception) {
            Timber.e(e, "Failed to create challenge in Firestore")
            Result.failure(e)
        }
    }
}
