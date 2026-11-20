package com.neosparkx.socialblock.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.neosparkx.socialblock.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PlayUpdateState {
    data object Idle : PlayUpdateState
    data object Checking : PlayUpdateState
    data class UpToDate(val checkedAtMillis: Long = System.currentTimeMillis()) : PlayUpdateState
    data class UpdateAvailable(
        val availableVersionCode: Int,
        val flexibleAllowed: Boolean,
        val immediateAllowed: Boolean,
        internal val info: AppUpdateInfo
    ) : PlayUpdateState
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : PlayUpdateState
    data object ReadyToInstall : PlayUpdateState
    data class StoreUnavailable(val message: String) : PlayUpdateState
}

/**
 * Play Store In-App Update checker supporting both automatic launch checks and on-demand checks
 * from the Settings / About screen. Gracefully handles sideloaded or pre-release builds without
 * crashing, with one-tap fallback to the Google Play Store listing.
 */
object PlayStoreUpdateChecker {

    private val _state = MutableStateFlow<PlayUpdateState>(PlayUpdateState.Idle)
    val state: StateFlow<PlayUpdateState> = _state.asStateFlow()

    @Volatile
    private var hasAutoCheckedThisSession = false

    @Volatile
    private var managerRef: AppUpdateManager? = null

    private val installListener = InstallStateUpdatedListener { installState ->
        when (installState.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                _state.value = PlayUpdateState.Downloading(
                    bytesDownloaded = installState.bytesDownloaded(),
                    totalBytes = installState.totalBytesToDownload().coerceAtLeast(1L)
                )
            }
            InstallStatus.DOWNLOADED -> {
                _state.value = PlayUpdateState.ReadyToInstall
            }
            InstallStatus.INSTALLED -> {
                _state.value = PlayUpdateState.UpToDate()
            }
            InstallStatus.FAILED, InstallStatus.CANCELED -> {
                _state.value = PlayUpdateState.Idle
            }
            else -> Unit
        }
    }

    private fun getManager(context: Context): AppUpdateManager {
        return managerRef ?: synchronized(this) {
            managerRef ?: AppUpdateManagerFactory.create(context.applicationContext).also { mgr ->
                runCatching { mgr.registerListener(installListener) }
                managerRef = mgr
            }
        }
    }

    /**
     * Silent automatic check triggered once per app session when `autoCheckUpdates` is enabled.
     */
    fun autoCheckIfNeeded(context: Context, enabled: Boolean) {
        if (!enabled || hasAutoCheckedThisSession) return
        hasAutoCheckedThisSession = true
        checkForUpdates(context, isManual = false)
    }

    /**
     * Checks Google Play Store for a newer version of SocialBlock.
     */
    fun checkForUpdates(context: Context, isManual: Boolean = true) {
        if (isManual) {
            _state.value = PlayUpdateState.Checking
        }
        runCatching {
            val manager = getManager(context)
            manager.appUpdateInfo
                .addOnSuccessListener { info ->
                    when {
                        info.installStatus() == InstallStatus.DOWNLOADED -> {
                            _state.value = PlayUpdateState.ReadyToInstall
                        }
                        info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                            info.availableVersionCode() > BuildConfig.VERSION_CODE -> {
                            _state.value = PlayUpdateState.UpdateAvailable(
                                availableVersionCode = info.availableVersionCode(),
                                flexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
                                immediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE),
                                info = info
                            )
                        }
                        else -> {
                            _state.value = PlayUpdateState.UpToDate()
                        }
                    }
                }
                .addOnFailureListener { err ->
                    val raw = err.message.orEmpty()
                    val friendly = when {
                        raw.contains("-10") || raw.contains("ERROR_APP_NOT_OWNED", ignoreCase = true) ->
                            "Installed outside Play Store — open Play Store to check"
                        raw.contains("-9") || raw.contains("ERROR_PLAY_STORE_NOT_FOUND", ignoreCase = true) ->
                            "Google Play Store unavailable on this device"
                        raw.contains("-3") || raw.contains("ERROR_API_NOT_AVAILABLE", ignoreCase = true) ->
                            "Play Store update API not available for this build"
                        else ->
                            "Unable to reach Play Store right now"
                    }
                    _state.value = if (isManual) PlayUpdateState.StoreUnavailable(friendly) else PlayUpdateState.Idle
                }
        }.onFailure {
            _state.value = if (isManual) {
                PlayUpdateState.StoreUnavailable("Unable to connect to Google Play Store")
            } else {
                PlayUpdateState.Idle
            }
        }
    }

    /**
     * Starts Google Play's native in-app update sheet when available, falling back to opening
     * the Play Store app listing directly if the in-app flow cannot start.
     */
    fun launchUpdateFlow(
        context: Context,
        launcher: ActivityResultLauncher<IntentSenderRequest>
    ) {
        val current = _state.value
        if (current is PlayUpdateState.ReadyToInstall) {
            completeFlexibleUpdate(context)
            return
        }
        if (current is PlayUpdateState.UpdateAvailable) {
            val updateType = if (current.flexibleAllowed) AppUpdateType.FLEXIBLE else AppUpdateType.IMMEDIATE
            val options = AppUpdateOptions.newBuilder(updateType).build()
            val started = runCatching {
                getManager(context).startUpdateFlowForResult(current.info, launcher, options)
            }.getOrDefault(false)
            if (!started) {
                openPlayStoreListing(context)
            }
        } else {
            openPlayStoreListing(context)
        }
    }

    fun completeFlexibleUpdate(context: Context) {
        runCatching { getManager(context).completeUpdate() }
    }

    fun openPlayStoreListing(context: Context) {
        val pkg = BuildConfig.APPLICATION_ID
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMarket = runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (!openedMarket) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(webIntent) }
        }
    }
}
