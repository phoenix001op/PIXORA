package com.framed.app.ui.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.framed.app.R
import com.framed.app.ui.components.PendingStagePane

@Composable
fun EditorScreen() {
    PendingStagePane(title = stringResource(R.string.nav_edit), stageLabel = "Stages 5 to 7")
}
