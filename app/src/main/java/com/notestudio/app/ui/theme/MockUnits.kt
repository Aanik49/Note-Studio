package com.notestudio.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The mocks are 842 px wide and read as 411 dp, so layout numbers can be written in mock pixels. */
private const val MOCK_PX_PER_DP = 2.048f

val Number.mdp: Dp get() = (toFloat() / MOCK_PX_PER_DP).dp
val Number.msp: TextUnit get() = (toFloat() / MOCK_PX_PER_DP).sp
