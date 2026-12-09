package com.framed.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.framed.app.R
import com.framed.app.ui.components.PendingStagePane

@Composable
fun SettingsScreen() {
    PendingStagePane(title = stringResource(R.string.nav_settings), stageLabel = "Stage 9")
}
