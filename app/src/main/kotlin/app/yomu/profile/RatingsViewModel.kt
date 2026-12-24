package app.yomu.profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.database.BookDao
import app.yomu.core.database.CatalogDao
import app.yomu.core.database.RatingDao
import app.yomu.core.database.RatingTierEntity
import app.yomu.core.database.WorkRatingEntity
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.model.DEFAULT_TIER_SPECS
import app.yomu.domain.model.RatedWork
import app.yomu.domain.model.RatingScale
import app.yomu.domain.model.RatingTier
import app.yomu.domain.model.TIER_COLOR_PALETTE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class TierGroupUi(
    val tier: RatingTier,
    val items: List<RatedWork>,
)

@Immutable
data class RatingsUiState(
    val primaryScale: RatingScale = RatingScale.STARS_5,
    val tiers: List<TierGroupUi> = emptyList(),
    val unrankedForTier: List<RatedWork> = emptyList(),
    val allWorks: List<RatedWork> = emptyList(),
    val ratedWorks: List<RatedWork> = emptyList(),
    val averageScore100: Double = 0.0,
    val loaded: Boolean = false,
)

class RatingsViewModel(
    private val ratingDao: RatingDao,
    private val bookDao: BookDao,
    private val catalogDao: CatalogDao,
    private val settings: AppSettings,
) : ViewModel() {

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (ratingDao.tiers().isEmpty()) {
                seedDefaults()
            }
        }
    }

    val state: StateFlow<RatingsUiState> = combine(
        settings.primaryRatingScale.flow,
        ratingDao.observeTiers(),
        ratingDao.observeRatings(),
        bookDao.observeRatingRows(),
        catalogDao.observeFavoriteOrRated(),
    ) { primaryScale, tierEntities, ratingEntities, bookRows, catalogRows ->
        val ratingsByKey = ratingEntities.associateBy { it.workKey }
        val works = buildList<RatedWork>(bookRows.size + catalogRows.size) {
            for (b in bookRows) {
                val key = "book:${b.id}"
                val row = ratingsByKey[key]
                val effectiveScore = row?.score100 ?: RatingScale.fromStars5(b.rating)
                add(
                    RatedWork(
                        workKey = key,
                        bookId = b.id,
                        catalogItemId = null,
                        title = b.title,
                        subtitle = b.authorsText.takeIf { it.isNotBlank() },
                        cover = b.coverPath,
                        isBook = true,
                        score100 = effectiveScore,
                        tierId = row?.tierId,
                        tierPosition = row?.tierPosition ?: 0,
                        updatedAt = row?.updatedAt ?: b.metaUpdatedAt.takeIf { it > 0 } ?: b.addedAt,
                    ),
                )
            }
            for (item in catalogRows) {
                val key = "title:${item.id}"
                val row = ratingsByKey[key]
                add(
                    RatedWork(
                        workKey = key,
                        bookId = null,
                        catalogItemId = item.id,
                        title = item.title,
                        subtitle = item.author?.takeIf { it.isNotBlank() },
                        cover = item.coverUrl,
                        isBook = false,
                        score100 = row?.score100 ?: 0,
                        tierId = row?.tierId,
                        tierPosition = row?.tierPosition ?: 0,
                        updatedAt = row?.updatedAt ?: item.addedAt,
                    ),
                )
            }
        }

        val tiers = tierEntities.map { t ->
            RatingTier(id = t.id, name = t.name, colorArgb = t.colorArgb, position = t.position)
        }
        val validTierIds = tiers.mapTo(HashSet()) { it.id }
        val byTier = works.filter { it.tierId != null && it.tierId in validTierIds }.groupBy { it.tierId!! }
        val tierGroups = tiers.map { tier ->
            val items = byTier[tier.id].orEmpty().sortedWith(compareBy<RatedWork> { it.tierPosition }.thenByDescending { it.score100 }.thenBy { it.title.lowercase() })
            TierGroupUi(tier = tier, items = items)
        }
        val unranked = works.filter { it.tierId == null || it.tierId !in validTierIds }
            .sortedWith(compareByDescending<RatedWork> { it.score100 }.thenBy { it.title.lowercase() })
        val rated = works.filter { it.score100 > 0 }
            .sortedWith(compareByDescending<RatedWork> { it.score100 }.thenByDescending { it.updatedAt }.thenBy { it.title.lowercase() })
        val avg = if (rated.isEmpty()) 0.0 else rated.map { it.score100 }.average()

        RatingsUiState(
            primaryScale = primaryScale,
            tiers = tierGroups,
            unrankedForTier = unranked,
            allWorks = works.sortedWith(compareByDescending<RatedWork> { it.score100 }.thenBy { it.title.lowercase() }),
            ratedWorks = rated,
            averageScore100 = avg,
            loaded = true,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RatingsUiState())

    fun setPrimaryScale(scale: RatingScale) {
        viewModelScope.launch {
            settings.primaryRatingScale.set(scale)
        }
    }

    fun setScore(work: RatedWork, score100: Int) {
        val clamped = score100.coerceIn(0, 100)
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val existing = ratingDao.getRating(work.workKey)
            val entity = WorkRatingEntity(
                workKey = work.workKey,
                bookId = work.bookId,
                catalogItemId = work.catalogItemId,
                score100 = clamped,
                tierId = existing?.tierId ?: work.tierId,
                tierPosition = existing?.tierPosition ?: work.tierPosition,
                updatedAt = now,
            )
            ratingDao.upsertRating(entity)
            val bookId = work.bookId
            if (bookId != null) {
                bookDao.setRating(listOf(bookId), RatingScale.toStars5(clamped), now)
            }
        }
    }

    fun assignTier(work: RatedWork, tierId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val existing = ratingDao.getRating(work.workKey)
            val pos = if (tierId != null) ratingDao.nextPositionInTier(tierId) else 0
            val entity = WorkRatingEntity(
                workKey = work.workKey,
                bookId = work.bookId,
                catalogItemId = work.catalogItemId,
                score100 = existing?.score100 ?: work.score100,
                tierId = tierId,
                tierPosition = pos,
                updatedAt = now,
            )
            ratingDao.upsertRating(entity)
        }
    }

    fun addTier(name: String, colorArgb: Int) {
        val trimmed = name.trim().take(24)
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = ratingDao.tiers()
            val nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
            ratingDao.insertTier(
                RatingTierEntity(
                    name = trimmed,
                    colorArgb = colorArgb,
                    position = nextPos,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun updateTier(tierId: Long, name: String, colorArgb: Int) {
        val trimmed = name.trim().take(24)
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = ratingDao.tiers().firstOrNull { it.id == tierId } ?: return@launch
            ratingDao.updateTier(existing.copy(name = trimmed, colorArgb = colorArgb))
        }
    }

    fun moveTier(tierId: Long, delta: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val list = ratingDao.tiers().toMutableList()
            val idx = list.indexOfFirst { it.id == tierId }
            val target = idx + delta
            if (idx < 0 || target !in list.indices) return@launch
            val item = list.removeAt(idx)
            list.add(target, item)
            list.forEachIndexed { pos, entity ->
                if (entity.position != pos) ratingDao.setTierPosition(entity.id, pos)
            }
        }
    }

    fun deleteTier(tierId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            ratingDao.unassignTier(tierId, System.currentTimeMillis())
            ratingDao.deleteTier(tierId)
            ratingDao.tiers().forEachIndexed { pos, entity ->
                if (entity.position != pos) ratingDao.setTierPosition(entity.id, pos)
            }
        }
    }

    fun resetDefaultTiers() {
        viewModelScope.launch(Dispatchers.IO) {
            ratingDao.clearTiers()
            seedDefaults()
        }
    }

    suspend fun exportTierListImage(
        dir: File,
        brand: String,
        title: String,
        subtitle: String,
        footer: String,
        hideCovers: Boolean,
        palette: TierListCard.Palette,
    ): File = withContext(Dispatchers.Default) {
        val snapshot = state.value
        val rows = snapshot.tiers.map { group ->
            TierListCard.TierRow(
                name = group.tier.name,
                colorArgb = group.tier.colorArgb,
                items = group.items.map { TierListCard.TierItem(it.title, it.cover) },
            )
        }
        TierListCard.render(
            file = File(dir, "yomu_tierlist.png"),
            content = TierListCard.Content(
                brand = brand,
                title = title,
                subtitle = subtitle,
                rows = rows,
                footer = footer,
                hideCovers = hideCovers,
            ),
            palette = palette,
        )
    }

    private suspend fun seedDefaults() {
        val now = System.currentTimeMillis()
        ratingDao.insertTiers(
            DEFAULT_TIER_SPECS.mapIndexed { idx, spec ->
                RatingTierEntity(
                    name = spec.name,
                    colorArgb = spec.colorArgb,
                    position = idx,
                    createdAt = now,
                )
            },
        )
    }

    fun nextSuggestedColor(currentCount: Int): Int =
        TIER_COLOR_PALETTE[currentCount % TIER_COLOR_PALETTE.size]

    suspend fun resolveWork(workKey: String): RatedWork? {
        state.value.allWorks.firstOrNull { it.workKey == workKey }?.let { return it }
        return withContext(Dispatchers.IO) {
            val row = ratingDao.getRating(workKey)
            when {
                workKey.startsWith("title:") -> {
                    val id = workKey.removePrefix("title:").toLongOrNull() ?: return@withContext null
                    val item = catalogDao.get(id) ?: return@withContext null
                    RatedWork(
                        workKey = workKey,
                        bookId = null,
                        catalogItemId = item.id,
                        title = item.title,
                        subtitle = item.author?.takeIf { it.isNotBlank() },
                        cover = item.coverUrl,
                        isBook = false,
                        score100 = row?.score100 ?: 0,
                        tierId = row?.tierId,
                        tierPosition = row?.tierPosition ?: 0,
                        updatedAt = row?.updatedAt ?: item.addedAt,
                    )
                }
                workKey.startsWith("book:") -> {
                    val id = workKey.removePrefix("book:").toLongOrNull() ?: return@withContext null
                    val book = bookDao.get(id) ?: return@withContext null
                    RatedWork(
                        workKey = workKey,
                        bookId = book.id,
                        catalogItemId = null,
                        title = book.title,
                        subtitle = book.authorsText.takeIf { it.isNotBlank() },
                        cover = book.coverPath,
                        isBook = true,
                        score100 = row?.score100 ?: RatingScale.fromStars5(book.rating),
                        tierId = row?.tierId,
                        tierPosition = row?.tierPosition ?: 0,
                        updatedAt = row?.updatedAt ?: book.addedAt,
                    )
                }
                else -> null
            }
        }
    }
}
