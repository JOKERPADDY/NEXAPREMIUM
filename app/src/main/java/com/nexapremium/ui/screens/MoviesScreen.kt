package com.nexapremium.ui.screens

import androidx.compose.runtime.Composable
import com.nexapremium.data.db.entity.ContinueWatchingEntity

@Composable
fun MoviesScreen(
    onMovieClick: (String, String) -> Unit,
    onSectionClick: (String) -> Unit,
    onContinueWatchingClick: ((ContinueWatchingEntity) -> Unit)? = null,
    onOpenDetails: ((ContinueWatchingEntity) -> Unit)? = null
) {
    TabContentScreen(
        tabName = "movies",
        onItemClick = onMovieClick,
        onSectionClick = onSectionClick,
        onContinueWatchingClick = onContinueWatchingClick ?: {},
        onOpenDetails = onOpenDetails
    )
}
