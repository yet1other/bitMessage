package com.yet1other.bit.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import com.yet1other.bit.resources.AppTokens

/** Android 200% / iOS AX2 and larger: layouts switch to their large-text form (wrap, compact status line). */
internal val isLargeText: Boolean
    @Composable get() = LocalDensity.current.fontScale >= AppTokens.FontScale.large

/** The largest sizes (iOS AX5 territory): drop secondary text such as the network chip's count. */
internal val isHugeText: Boolean
    @Composable get() = LocalDensity.current.fontScale >= AppTokens.FontScale.huge
