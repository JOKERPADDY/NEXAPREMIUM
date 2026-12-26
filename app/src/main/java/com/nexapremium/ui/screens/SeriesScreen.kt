package com.nexapremium.ui.screens

import androidx.compose.runtime.Composable
import com.nexapremium.data.db.entity.ContinueWatchingEntity

@Composable
fun SeriesScreen(
    onSeriesClick: (String, String) -> Unit,
    onSectionClick: (String) -> Unit,
    onContinueWatchingClick: ((ContinueWatchingEntity) -> Unit)? = null,
    onOpenDetails: ((ContinueWatchingEntity) -> Unit)? = null
) {
    TabContentScreen(
        tabName = "series",
        onItemClick = onSeriesClick,
        onSectionClick = onSectionClick,
        onContinueWatchingClick = onContinueWatchingClick ?: {},
        onOpenDetails = onOpenDetails
    )
}
