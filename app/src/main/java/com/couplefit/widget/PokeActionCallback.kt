package com.couplefit.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.couplefit.domain.model.PLACEHOLDER_COUPLE_ID
import com.couplefit.domain.model.PLACEHOLDER_PARTNER_ID
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Background action callback invoked when the user taps the inline "Poke"
 * action button directly from the CoupleFit Home Screen Glance widget (FLOW-01).
 *
 * Runs without launching MainActivity or triggering cold start latency.
 */
class PokeActionCallback : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        Timber.d("PokeActionCallback triggered from Glance Home Screen Widget (FLOW-01)")
        CoupleFitAppWidget.markPoked()

        withContext(Dispatchers.IO) {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    WidgetEntryPoint::class.java
                )
                // Only a real, linked couple can receive a nudge (the rules reject anything else).
                val session = entryPoint.authManager().getCurrentSession()
                val coupleId = session?.coupleId
                val partnerId = session?.partnerId
                if (session == null || coupleId.isNullOrBlank() || coupleId == PLACEHOLDER_COUPLE_ID ||
                    partnerId.isNullOrBlank() || partnerId == PLACEHOLDER_PARTNER_ID
                ) {
                    Timber.d("Widget poke skipped: no linked partner")
                } else {
                    entryPoint.partnerRepository().sendNudge(
                        coupleId = coupleId,
                        senderUid = session.uid,
                        senderName = session.displayName.ifBlank { null },
                        recipientUid = partnerId,
                        message = "Poked you from Home Screen! Time to move!"
                    ).onSuccess { Timber.d("Delivered widget poke nudge to partner") }
                        .onFailure { Timber.w(it, "Widget poke nudge was not delivered") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Widget poke could not be sent")
            }
        }

        // Refresh all widget instances to show optimistic confirmation
        CoupleFitAppWidget().updateAll(context)
    }
}
