package dev.chopchop.search.overlay

import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.search.MatchTier
import dev.chopchop.search.search.SearchSnapshot

internal data class CategorySelectionState(
    val selectedCategory: SearchCategory = SearchCategory.APPS,
    val userLockedCategory: SearchCategory? = null,
    val lockedAtQuery: String? = null,
) {
    val isUserLocked: Boolean get() = userLockedCategory != null
}

internal data class AutoJumpResolution(
    val immediateCategory: SearchCategory,
    val immediateSelection: CategorySelectionState,
    val delayedJumpCategory: SearchCategory? = null,
    val delayedSelection: CategorySelectionState? = null,
)

internal object OverlayAutoJumpReducer {
    fun resolveSelection(
        snapshot: SearchSnapshot,
        enabledSet: Set<SearchCategory>,
        selection: CategorySelectionState,
    ): AutoJumpResolution {
        if (snapshot.query.trim().isEmpty()) {
            val effectiveCategory =
                selection.selectedCategory.takeIf { enabledSet.contains(it) }
                    ?: snapshot.defaultCategory
            val normalizedSelection =
                CategorySelectionState(
                    selectedCategory = effectiveCategory,
                    userLockedCategory = selection.userLockedCategory?.takeIf { enabledSet.contains(it) },
                    lockedAtQuery = selection.lockedAtQuery,
                )
            return AutoJumpResolution(
                immediateCategory = effectiveCategory,
                immediateSelection = normalizedSelection,
            )
        }

        val lockedCategory = selection.userLockedCategory?.takeIf { enabledSet.contains(it) }
        if (lockedCategory != null) {
            val isCurrentQueryLocked = selection.lockedAtQuery == snapshot.query
            val lockedMatchCount = snapshot.matchCountFor(lockedCategory)
            val targetCategory = snapshot.autoJumpCategory
            val targetMatchCount = snapshot.matchCountFor(targetCategory)

            val targetSelected =
                when {
                    isCurrentQueryLocked -> lockedCategory
                    lockedMatchCount > 0 -> lockedCategory
                    targetMatchCount > 0 -> targetCategory
                    else -> selection.selectedCategory.takeIf { enabledSet.contains(it) } ?: lockedCategory
                }

            val updatedSelection =
                CategorySelectionState(
                    selectedCategory = targetSelected,
                    userLockedCategory = lockedCategory,
                    lockedAtQuery = selection.lockedAtQuery,
                )
            return AutoJumpResolution(
                immediateCategory = targetSelected,
                immediateSelection = updatedSelection,
            )
        }

        val validActive = selection.selectedCategory.takeIf { enabledSet.contains(it) }
        if (validActive == null) {
            val fallback = snapshot.autoJumpCategory
            return AutoJumpResolution(
                immediateCategory = fallback,
                immediateSelection = CategorySelectionState(selectedCategory = fallback, userLockedCategory = null),
            )
        }

        val currentCount = snapshot.matchCountFor(validActive)
        val targetCategory = snapshot.autoJumpCategory
        val targetCount = snapshot.matchCountFor(targetCategory)

        if (validActive == targetCategory || targetCount == 0) {
            return AutoJumpResolution(
                immediateCategory = validActive,
                immediateSelection = CategorySelectionState(selectedCategory = validActive, userLockedCategory = null),
            )
        }

        if (currentCount == 0 && targetCount > 0) {
            return AutoJumpResolution(
                immediateCategory = targetCategory,
                immediateSelection = CategorySelectionState(selectedCategory = targetCategory, userLockedCategory = null),
            )
        }

        if (!shouldAutoJump(snapshot, validActive, targetCategory)) {
            return AutoJumpResolution(
                immediateCategory = validActive,
                immediateSelection = CategorySelectionState(selectedCategory = validActive, userLockedCategory = null),
            )
        }

        return AutoJumpResolution(
            immediateCategory = validActive,
            immediateSelection = selection,
            delayedJumpCategory = targetCategory,
            delayedSelection = CategorySelectionState(selectedCategory = targetCategory, userLockedCategory = null),
        )
    }

    fun resolveImeGoCategory(
        currentState: OverlayUiState,
        selection: CategorySelectionState,
        visibleCategory: SearchCategory?,
    ): SearchCategory {
        if (visibleCategory != null) return visibleCategory
        val active = currentState.selectedCategory
        val snapshot = currentState.snapshot
        val locked = selection.userLockedCategory?.takeIf { currentState.enabledCategoriesSet.contains(it) }
        if (locked != null) {
            val isCurrentQueryLocked = selection.lockedAtQuery == currentState.query
            val lockedCount = snapshot.matchCountFor(locked)
            val jump = snapshot.autoJumpCategory
            return if (!isCurrentQueryLocked && lockedCount == 0 && snapshot.matchCountFor(jump) > 0) jump else locked
        }
        val currentCount = snapshot.matchCountFor(active)
        val targetCategory = snapshot.autoJumpCategory
        val targetCount = snapshot.matchCountFor(targetCategory)
        if (active == targetCategory || targetCount == 0) return active
        if (currentCount == 0 && targetCount > 0) return targetCategory
        return if (shouldAutoJump(snapshot, active, targetCategory)) targetCategory else active
    }

    private fun shouldAutoJump(
        snapshot: SearchSnapshot,
        active: SearchCategory,
        targetCategory: SearchCategory,
    ): Boolean {
        val targetBestTier = snapshot.bestTierFor(targetCategory)
        val currentBestTier = snapshot.bestTierFor(active)
        val targetHasSuperiorExactOrPrefix =
            targetBestTier == MatchTier.EXACT_OR_PREFIX &&
                (currentBestTier == null || targetBestTier.baseScore > currentBestTier.baseScore)
        return active == snapshot.defaultCategory ||
            targetCategory == SearchCategory.APPS ||
            targetHasSuperiorExactOrPrefix
    }
}
