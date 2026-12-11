package org.basadrito.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.basadrito.app.designsystem.AppearancePreferences
import org.basadrito.app.designsystem.BasadritoTheme
import org.basadrito.app.feature.settings.AppUpdateControls
import org.basadrito.app.feature.settings.AppUpdateDialog
import org.basadrito.app.feature.settings.LocalAppUpdateControls
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class UpdateFileProvider : FileProvider()

private data class AndroidUpdate(
    val version: String,
    val versionCode: Int,
    val sha256: String,
    val size: Long,
)

@Composable
internal fun AndroidUpdates(appearance: AppearancePreferences, content: @Composable () -> Unit) {
    if (BuildConfig.UPDATE_REPOSITORY.isEmpty()) {
        content()
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<AndroidUpdate?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    fun downloadAndInstall() {
        val available = update ?: return
        if (downloading) return
        scope.launch {
            downloading = true
            failed = false
            try {
                val apk = downloadUpdate(context, available)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
                update = null
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                failed = true
            } finally {
                downloading = false
            }
        }
    }

    val installPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (context.canInstallUpdates()) downloadAndInstall()
        }

    val status =
        when {
            checking -> stringResource(R.string.update_checking)
            update != null -> stringResource(R.string.update_available)
            failed -> stringResource(R.string.update_check_failed)
            checked -> stringResource(R.string.update_current)
            else -> null
        }
    val controls =
        AppUpdateControls(BuildConfig.VERSION_NAME, status, checking || downloading) {
            if (!checking) {
                checking = true
                scope.launch {
                    try {
                        failed = false
                        update = checkForUpdate()
                        checked = update == null
                    } catch (_: IOException) {
                        failed = true
                    } catch (_: JSONException) {
                        failed = true
                    } finally {
                        checking = false
                    }
                }
            }
        }
    CompositionLocalProvider(LocalAppUpdateControls provides controls, content = content)

    val available = update ?: return
    val message =
        when {
            downloading -> stringResource(R.string.update_downloading)
            failed -> stringResource(R.string.update_failed)
            else -> stringResource(R.string.update_description, available.version)
        }
    BasadritoTheme(mode = appearance.mode.collectAsState().value, appearance = appearance) {
        AppUpdateDialog(
            title = stringResource(R.string.update_available),
            message = message,
            confirm = stringResource(R.string.update_download),
            dismiss = stringResource(R.string.update_later),
            enabled = !downloading,
            onConfirm = {
                if (context.canInstallUpdates()) {
                    downloadAndInstall()
                } else {
                    try {
                        installPermission.launch(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.fromParts("package", context.packageName, null),
                            )
                        )
                    } catch (_: android.content.ActivityNotFoundException) {
                        failed = true
                    }
                }
            },
            onDismiss = {
                update = null
                failed = false
            },
        )
    }
}

private fun Context.canInstallUpdates(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()

private val releasesUrl: String
    get() = "https://github.com/${BuildConfig.UPDATE_REPOSITORY}/releases"

private val stableVersion = Regex("[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}")
private val betaVersion = Regex("${stableVersion.pattern}-beta\\.[1-9][0-9]{0,2}")

private suspend fun checkForUpdate(): AndroidUpdate? =
    withContext(Dispatchers.IO) {
        val location =
            if (BuildConfig.UPDATE_BETA)
                "$releasesUrl/download/${latestBetaTag() ?: return@withContext null}"
            else "$releasesUrl/latest/download"
        val manifest = openDownload("$location/android-update.json")
        val update = JSONObject(manifest.getInputStream().bufferedReader().use { it.readText() })
        val version = update.getString("version")
        val versionCode = update.getInt("versionCode")
        val sha256 = update.getString("sha256")
        val size = update.getLong("size")
        if (
            !version.matches(if (BuildConfig.UPDATE_BETA) betaVersion else stableVersion) ||
                !sha256.matches(Regex("[0-9a-f]{64}")) ||
                size <= 0
        )
            throw IOException("Unexpected update manifest")
        if (versionCode <= BuildConfig.VERSION_CODE) return@withContext null
        AndroidUpdate(version, versionCode, sha256, size)
    }

private fun latestBetaTag(): String? {
    val api = "https://api.github.com/repos/${BuildConfig.UPDATE_REPOSITORY}/releases"
    var page = 1
    do {
        val connection = openDownload("$api?per_page=100&page=$page")
        val releases = JSONArray(connection.getInputStream().bufferedReader().use { it.readText() })
        for (index in 0 until releases.length()) {
            val release = releases.getJSONObject(index)
            val tag = release.getString("tag_name")
            if (
                release.getBoolean("prerelease") &&
                    !release.getBoolean("draft") &&
                    tag.startsWith('v') &&
                    tag.drop(1).matches(betaVersion)
            )
                return tag
        }
        page++
    } while (releases.length() == 100)
    return null
}

private suspend fun downloadUpdate(context: Context, update: AndroidUpdate): File =
    withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "app-updates")
        directory.mkdirs()
        val temporary = File.createTempFile("update-", ".apk", directory)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val download =
                openDownload("$releasesUrl/download/v${update.version}/Basadrito-Android.apk")
            download.getInputStream().buffered().use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > update.size) throw IOException("Unexpected APK size")
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                    if (total != update.size) throw IOException("Incomplete APK")
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (actual != update.sha256) throw IOException("Unexpected APK digest")
            val apk = File(directory, "${update.versionCode}.apk")
            if (!temporary.renameTo(apk)) throw IOException("Could not prepare APK")
            directory
                .listFiles()
                ?.filter { it != apk && !it.name.startsWith("update-") }
                ?.forEach { it.delete() }
            apk
        } finally {
            temporary.delete()
        }
    }

private fun openDownload(url: String) =
    URI.create(url).toURL().openConnection().apply {
        connectTimeout = 10_000
        readTimeout = 15_000
    }
