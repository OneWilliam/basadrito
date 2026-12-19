package org.basadrito.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import kotlinx.coroutines.CompletableDeferred
import org.basadrito.app.designsystem.BasadritoTheme
import org.basadrito.app.designsystem.LocalAppIconPreferences
import org.basadrito.app.feature.auth.AuthUiState
import org.basadrito.app.feature.auth.LoginScreen
import org.basadrito.app.feature.evaluation.IntranetEvaluationPanel

class MainActivity : ComponentActivity() {
    private val searchShortcut = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onKeyShortcut(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (event.isCtrlPressed && keyCode == android.view.KeyEvent.KEYCODE_K && searchShortcut.subscriptionCount.value > 0)
            return searchShortcut.tryEmit(Unit)
        return super.onKeyShortcut(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // El deep link (basadrito://consultor o el App Link https) solo trae la app al frente
        // después de autorizar; no transporta datos que procesar.
    }

    override fun onStart() {
        super.onStart()
        (application as BasadritoApplication).gradeScreenStarted()
    }

    override fun onStop() {
        (application as BasadritoApplication).gradeScreenStopped()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        MessageWatchScheduler.syncWork(this)
        if (MessageWatchStore(this).instant) MessageWatchScheduler.startInstant(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val dependencies = application as BasadritoApplication
            val selection = remember { arrayOfNulls<CompletableDeferred<Uri?>>(1) }
            val picker =
                rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    selection[0]?.complete(uri)
                }
            val notificationPermission =
                rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            val requestNotificationPermission = rememberUpdatedState {
                if (android.os.Build.VERSION.SDK_INT >= 33)
                    notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            val systemNotifications = remember {
                AndroidSystemNotifications(this, dependencies.diagnostics) {
                    requestNotificationPermission.value()
                }
            }
            val notificationPreferences = remember { AndroidNotificationPreferences(applicationContext) }
            val appIconPreferences = remember { AndroidAppIconPreferences(applicationContext) }
            val speech = remember { AndroidConsultantStt(applicationContext) }
            val recognition = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                speech.finish(if (it.resultCode == RESULT_OK) it.data else null)
            }
            androidx.compose.runtime.DisposableEffect(speech, recognition) {
                speech.launch = { recognition.launch(it) }
                onDispose { speech.cancelar(); speech.launch = null }
            }
            val consultantVoice = remember { AndroidConsultantVoice(this) }
            val consultantHistory = remember { AndroidConsultantHistory(applicationContext) }
            val consultantModes = remember { AndroidConsultantModes(applicationContext) }

            androidx.compose.runtime.CompositionLocalProvider(
                org.basadrito.app.navigation.LocalSearchShortcut provides searchShortcut,
                org.basadrito.app.feature.tools.LocalConsultantStt provides speech,
                org.basadrito.app.feature.tools.LocalConsultantVoice provides consultantVoice,
                org.basadrito.app.feature.tools.LocalConsultantHistory provides consultantHistory,
                org.basadrito.app.feature.tools.LocalConsultantModePlatform provides consultantModes,
                org.basadrito.app.feature.settings.LocalNotificationPreferences provides notificationPreferences,
                LocalAppIconPreferences provides appIconPreferences,
            ) {
                AndroidUpdates(dependencies.container.appearance) {
                    App(
                        dependencies.container,
                        saveCourseFile = { account, course, name, mime, bytes ->
                            AndroidCourseFiles(this).save(account, course, name, mime, bytes)
                        },
                        openCourseFile = { account, course, file ->
                            AndroidCourseFiles(this).open(account, course, file)
                        },
                        discardCourseFile = { account, course, file ->
                            AndroidCourseFiles(this).discard(account, course, file)
                        },
                        selectAssignmentFile = {
                            check(selection[0] == null) { "Ya hay un selector abierto." }
                            val pending = CompletableDeferred<Uri?>()
                            selection[0] = pending
                            try {
                                picker.launch(arrayOf("*/*"))
                                pending.await()?.let { AndroidCourseFiles(this).readSelection(it) }
                            } finally {
                                selection[0] = null
                            }
                        },
                        systemNotifications = systemNotifications,
                        onDarkChanged = { dark ->
                            val style =
                                if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                        },
                    ) { onConfirmed, onSignOut ->
                        IntranetEvaluationPanel(
                            prepareBrowser = dependencies.evaluationSession::prepareBrowser,
                            confirmAccess = dependencies.evaluationSession::confirmAccess,
                            clearBrowser = dependencies.evaluationSession::clearBrowser,
                            onConfirmed = onConfirmed,
                            onSignOut = onSignOut,
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    BasadritoTheme {
        LoginScreen(
            state = AuthUiState(),
            onUsernameChange = {},
            onMoodlePasswordChange = {},
            onIntranetPasswordChange = {},
            onLogin = {},
        )
    }
}
