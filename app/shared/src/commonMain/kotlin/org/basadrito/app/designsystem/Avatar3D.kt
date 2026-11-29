package org.basadrito.app.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Avatar de Basadrito. En Android es el modelo 3D (GLB con materiales PBR) renderizado
 * con SceneView/Filament; en escritorio, web e iOS cae a la mascota 2D del sistema de diseño.
 */
@Composable
expect fun BasadritoAvatar3D(modifier: Modifier = Modifier)
