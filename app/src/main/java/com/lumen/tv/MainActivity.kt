package com.lumen.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lumen.tv.api.LibraryApi
import com.lumen.tv.api.LibraryItem
import com.lumen.tv.api.Media
import com.lumen.tv.api.RailData
import com.lumen.tv.api.TmdbApi
import com.lumen.tv.ui.components.NavTab
import com.lumen.tv.ui.components.TopNav
import com.lumen.tv.ui.screens.DetailsScreen
import com.lumen.tv.ui.screens.HomeScreen
import com.lumen.tv.ui.screens.LibraryScreen
import com.lumen.tv.ui.screens.PlayerScreen
import com.lumen.tv.ui.theme.LumenColors
import com.lumen.tv.ui.theme.LumenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LumenTheme {
                LumenApp()
            }
        }
    }
}

@Composable
private fun LumenApp() {
    var activeTab by remember { mutableStateOf(NavTab.HOME) }
    var selectedMedia by remember { mutableStateOf<Media?>(null) }
    var libraryPath by remember { mutableStateOf("/") }
    var playingFile by remember { mutableStateOf<LibraryItem?>(null) }
    var progressRefreshKey by remember { mutableIntStateOf(0) }

    // Cache TMDB Home data + scroll position across Details/Library round-trips.
    var homeRails by remember { mutableStateOf<List<RailData>>(emptyList()) }
    var homeFeatured by remember { mutableStateOf<List<Media>>(emptyList()) }
    var homeStatus by remember { mutableStateOf("loading") }
    val homeScrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        try {
            val data = TmdbApi.fetchHomeRails()
            homeRails = data
            homeFeatured = data.firstOrNull()?.items
                ?.filter { !it.backdropPath.isNullOrBlank() }
                ?.take(10)
                ?: emptyList()
            homeStatus = "ready"
        } catch (_: Exception) {
            homeStatus = "error"
        }
    }

    val handleSelectMedia = remember {
        { media: Media -> selectedMedia = media }
    }

    val handleTabSelect = remember {
        { tab: NavTab ->
            selectedMedia = null
            playingFile = null
            if (tab == NavTab.LIBRARY) {
                libraryPath = "/"
            }
            activeTab = tab
        }
    }

    BackHandler(
        enabled = playingFile != null || selectedMedia != null || activeTab != NavTab.HOME,
    ) {
        when {
            playingFile != null -> {
                playingFile = null
                progressRefreshKey += 1
            }
            selectedMedia != null -> selectedMedia = null
            activeTab == NavTab.LIBRARY && libraryPath != "/" -> {
                libraryPath = LibraryApi.parentOf(libraryPath)
            }
            else -> activeTab = NavTab.HOME
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LumenColors.Background),
    ) {
        when {
            playingFile != null -> {
                PlayerScreen(
                    file = playingFile!!,
                    onClose = {
                        playingFile = null
                        progressRefreshKey += 1
                    },
                )
            }
            selectedMedia != null -> {
                DetailsScreen(
                    media = selectedMedia!!,
                    onPlay = {},
                    onWatchLater = {},
                )
            }
            activeTab == NavTab.HOME -> {
                HomeScreen(
                    visible = true,
                    rails = homeRails,
                    featured = homeFeatured,
                    status = homeStatus,
                    scrollState = homeScrollState,
                    onSelectMedia = handleSelectMedia,
                    onSelectTab = handleTabSelect,
                )
            }
            activeTab == NavTab.LIBRARY -> {
                LibraryScreen(
                    path = libraryPath,
                    progressRefreshKey = progressRefreshKey,
                    onSelectTab = handleTabSelect,
                    onOpenFolder = { libraryPath = it },
                    onPlayFile = { playingFile = it },
                )
            }
            activeTab == NavTab.SETTINGS -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LumenColors.Background),
                ) {
                    TopNav(
                        current = NavTab.SETTINGS,
                        solid = true,
                        onSelectTab = handleTabSelect,
                    )
                }
            }
        }
    }
}
