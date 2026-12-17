package com.example.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.camera.CameraScreen
import com.example.ui.camera.CameraViewModel
import com.example.ui.editor.EditorScreen
import com.example.ui.editor.EditorViewModel
import kotlinx.serialization.Serializable

@Serializable
data object CameraRoute

@Serializable
data class EditorRoute(val imageUriString: String? = null)

@Composable
fun LuminaNavGraph() {
    val navController = rememberNavController()
    val cameraViewModel: CameraViewModel = viewModel()

    NavHost(
        navController = navController,
        startDestination = CameraRoute
    ) {
        composable<CameraRoute> {
            CameraScreen(
                viewModel = cameraViewModel,
                onOpenEditor = { uri ->
                    navController.navigate(EditorRoute(imageUriString = uri?.toString()))
                }
            )
        }

        composable<EditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<EditorRoute>()
            val editorViewModel: EditorViewModel = viewModel()
            val initialUri = route.imageUriString?.let { Uri.parse(it) }

            EditorScreen(
                initialUri = initialUri,
                viewModel = editorViewModel,
                onNavigateBack = { navController.popBackStack() },
                onPhotoSaved = { savedUri ->
                    cameraViewModel.setLastCapturedUri(savedUri)
                }
            )
        }
    }
}
