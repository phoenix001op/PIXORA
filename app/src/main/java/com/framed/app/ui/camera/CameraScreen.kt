package com.framed.app.ui.camera

import android.Manifest
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.framed.app.R
import com.framed.app.ui.components.PendingStagePane
import com.framed.app.ui.components.PermissionGate

/**
 * Camera entry point. The permission gate is final; the live preview and capture
 * replace [PendingStagePane] in Stage 2.
 */
@Composable
fun CameraScreen() {
    PermissionGate(
        permission = Manifest.permission.CAMERA,
        title = stringResource(R.string.permission_camera_title),
        rationale = stringResource(R.string.permission_camera_rationale),
    ) {
        PendingStagePane(title = stringResource(R.string.nav_camera), stageLabel = "Stage 2")
    }
}
