package com.example.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val pullState = rememberPullToRefreshState()
    var localRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(localRefreshing, isRefreshing) {
        if (localRefreshing) {
            delay(650L)
            if (!isRefreshing) {
                localRefreshing = false
            } else {
                delay(4_500L)
                localRefreshing = false
            }
        }
    }

    LaunchedEffect(isRefreshing) {
        if (!isRefreshing && localRefreshing) {
            delay(250L)
            localRefreshing = false
        }
    }

    val effectiveRefreshing = isRefreshing || localRefreshing

    PullToRefreshBox(
        isRefreshing = effectiveRefreshing,
        onRefresh = {
            localRefreshing = true
            onRefresh()
        },
        state = pullState,
        contentAlignment = contentAlignment,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = effectiveRefreshing,
                containerColor = MaterialTheme.colorScheme.surface,
                color = Color(0xFFD91E2A),
                modifier = Modifier.align(Alignment.TopCenter)
            )
        },
        modifier = modifier.then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        content = content
    )
}
