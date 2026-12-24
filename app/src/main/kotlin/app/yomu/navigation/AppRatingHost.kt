package app.yomu.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.database.WorkRatingEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.AppRatingController
import app.yomu.core.ui.components.TierPlacementInfo
import app.yomu.core.ui.components.UiRatingScale
import app.yomu.core.ui.components.WorkRatingInfo
import app.yomu.domain.model.RatingScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

@Immutable
data class TierListNavRequest(
    val nonce: Int = 0,
    val focusWorkKey: String? = null,
)

private fun RatingScale.toUiScale(): UiRatingScale = when (this) {
    RatingScale.TIER -> UiRatingScale.TIER
    RatingScale.STARS_5 -> UiRatingScale.STARS_5
    RatingScale.SCORE_10 -> UiRatingScale.SCORE_10
    RatingScale.SCORE_100 -> UiRatingScale.SCORE_100
}

@Composable
internal fun rememberAppRatingController(
    db: YomuDatabase,
    settings: AppSettings,
    onOpenTierList: (String?) -> Unit,
): AppRatingController {
    val scope = rememberCoroutineScope()
    val openTierLatest by rememberUpdatedState(onOpenTierList)

    val primaryScale by settings.primaryRatingScale.flow.collectAsStateWithLifecycle(
        initialValue = RatingScale.STARS_5,
    )

    val ratingsFlow = remember(db) {
        combine(
            db.ratings().observeTiers(),
            db.ratings().observeRatings(),
        ) { tiers, ratings ->
            val tierById = tiers.associateBy { it.id }
            val ranksByTier = ratings
                .filter { it.tierId != null && it.tierId in tierById }
                .groupBy { it.tierId!! }
                .mapValues { (_, list) ->
                    list.sortedWith(
                        compareBy<WorkRatingEntity> { it.tierPosition }
                            .thenByDescending { it.score100 }
                            .thenBy { it.workKey },
                    ).mapIndexed { index, entity -> entity.workKey to (index + 1) }.toMap()
                }

            buildMap<String, WorkRatingInfo>(ratings.size) {
                for (row in ratings) {
                    val tierEntity = row.tierId?.let { tierById[it] }
                    val placement = if (tierEntity != null) {
                        val rank = ranksByTier[tierEntity.id]?.get(row.workKey) ?: 1
                        TierPlacementInfo(
                            tierName = tierEntity.name,
                            tierColorArgb = tierEntity.colorArgb,
                            rankInTier = rank,
                        )
                    } else {
                        null
                    }
                    put(
                        row.workKey,
                        WorkRatingInfo(
                            score100 = row.score100,
                            tier = placement,
                        ),
                    )
                }
            }
        }.flowOn(Dispatchers.Default)
    }

    val ratingsMap by ratingsFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val primaryUiScale = primaryScale.toUiScale()

    return remember(primaryUiScale, ratingsMap, db, scope) {
        object : AppRatingController {
            override val primaryScale: UiRatingScale = primaryUiScale

            @Composable
            override fun observeWork(workKey: String, fallbackStars5: Int): WorkRatingInfo {
                return ratingsMap[workKey] ?: WorkRatingInfo(score100 = RatingScale.fromStars5(fallbackStars5))
            }

            override fun setScore100(workKey: String, bookId: Long?, catalogItemId: Long?, score100: Int) {
                val clamped = score100.coerceIn(0, 100)
                scope.launch(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val existing = db.ratings().getRating(workKey)
                    db.ratings().upsertRating(
                        WorkRatingEntity(
                            workKey = workKey,
                            bookId = bookId ?: existing?.bookId,
                            catalogItemId = catalogItemId ?: existing?.catalogItemId,
                            score100 = clamped,
                            tierId = existing?.tierId,
                            tierPosition = existing?.tierPosition ?: 0,
                            updatedAt = now,
                        ),
                    )
                    if (bookId != null) {
                        db.books().setRating(listOf(bookId), RatingScale.toStars5(clamped), now)
                    }
                }
            }

            override fun openTierList(workKey: String?) {
                openTierLatest(workKey)
            }
        }
    }
}
