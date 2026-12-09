package com.framed.app.ui.gallery

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.framed.app.R
import com.framed.app.ui.components.PendingStagePane

@Composable
fun GalleryScreen() {
    PendingStagePane(title = stringResource(R.string.nav_gallery), stageLabel = "Stage 8")
}
