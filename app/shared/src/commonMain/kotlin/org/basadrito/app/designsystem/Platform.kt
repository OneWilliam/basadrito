package org.basadrito.app.designsystem

/**
 * `true` en las plataformas de escritorio (JVM: Windows, macOS, Linux). El shell decide con esto si
 * pinta riel + topbar de escritorio o la cabecera móvil, en lugar de deducirlo del ancho de la
 * ventana.
 */
expect val isDesktopPlatform: Boolean
