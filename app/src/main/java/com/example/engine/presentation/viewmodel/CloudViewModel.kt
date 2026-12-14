package com.example.presentation.viewmodel

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.DriveClient
import com.example.domain.model.ActivityLogEntry
import com.example.domain.model.ActivityLogType
import com.example.domain.model.AppFailure
import com.example.domain.model.AppResult
import com.example.domain.model.AppSettings
import com.example.domain.model.AuthAccount
import com.example.domain.model.CloudSyncStatus
import com.example.domain.model.DriveQuotaResult
import com.example.domain.model.PdfFile
import com.example.domain.model.QueueStatus
import com.example.domain.model.StorageBreakdownResult
import com.example.domain.model.SyncQueueFilter
import com.example.domain.model.SyncQueueItem
import com.example.domain.repository.ActivityLogRepository
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import com.example.domain.usecase.GetDriveQuotaUseCase
import com.example.domain.usecase.StorageBreakdownUseCase
import com.example.domain.usecase.SyncLibraryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CloudUiState(
    val account: AuthAccount = AuthAccount(null, null, null, isSignedIn = false, hasDriveAccess = false),
    val settings: AppSettings = AppSettings(),
    val syncStatus: CloudSyncStatus = CloudSyncStatus.NotConnected,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val allQueueItems: List<SyncQueueItem> = emptyList(),
    val filteredQueueItems: List<SyncQueueItem> = emptyList(),
    val selectedQueueFilter: SyncQueueFilter = SyncQueueFilter.ALL,
    val isOffline: Boolean = false,
    val isTokenExpired: Boolean = false,
    val isDriveQuotaFull: Boolean = false,
    val driveQuota: DriveQuotaResult = DriveQuotaResult.NotConnected,
    val driveFolderFileCount: Int = 0,
    val driveFolderSizeBytes: Long = 0L,
    val appStorageTotalLocalBytes: Long = 0L,
    val recentActivityLogs: List<ActivityLogEntry> = emptyList(),
    val isRefreshing: Boolean = false,
    val showSignOutDialog: Boolean = false,
    val showDisconnectDriveDialog: Boolean = false,
    val showAllowMobileDataDialog: Boolean = false,
    val selectedFileForDetails: PdfFile? = null,
    val selectedQueueItem: SyncQueueItem? = null
)

sealed interface CloudEvent {
    data class ShowMessage(val message: String) : CloudEvent
    data object OpenAccountDetails : CloudEvent
    data object OpenActivityLog : CloudEvent
}

/**
 * Reactive ViewModel for the rebuilt Google Drive Cloud screen.
 */
@HiltViewModel
class CloudViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val syncRepository: SyncRepository,
    private val pdfRepository: PdfRepository,
    private val activityLogRepository: ActivityLogRepository,
    private val syncLibraryUseCase: SyncLibraryUseCase,
    private val getDriveQuotaUseCase: GetDriveQuotaUseCase,
    private val storageBreakdownUseCase: StorageBreakdownUseCase,
    private val driveClient: DriveClient,
    private val connectivityManager: ConnectivityManager
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(SyncQueueFilter.ALL)
    private val _isRefreshing = MutableStateFlow(false)
    private val _driveQuota = MutableStateFlow<DriveQuotaResult>(DriveQuotaResult.NotConnected)
    private val _driveFolderMetrics = MutableStateFlow(0 to 0L)
    private val _appStorageTotalLocal = MutableStateFlow(0L)
    private val _showSignOutDialog = MutableStateFlow(false)
    private val _showDisconnectDriveDialog = MutableStateFlow(false)
    private val _showAllowMobileDataDialog = MutableStateFlow(false)
    private val _selectedFileForDetails = MutableStateFlow<PdfFile?>(null)
    private val _selectedQueueItem = MutableStateFlow<SyncQueueItem?>(null)
    private var temporaryAllowMobileData = false

    private val _events = MutableSharedFlow<CloudEvent>()
    val events: SharedFlow<CloudEvent> = _events.asSharedFlow()

    val uiState: StateFlow<CloudUiState> = combine(
        combine(
            authRepository.observeAccount(),
            settingsRepository.observeSettings(),
            syncRepository.observeQueue(),
            _selectedFilter.asStateFlow(),
            syncRepository.observeIsSyncing()
        ) { account, settings, queue, filter, isSyncing ->
            val pending = queue.filter { it.status == QueueStatus.PENDING || it.status == QueueStatus.RUNNING }
            val failed = queue.filter { it.status == QueueStatus.FAILED }
            val filtered = when (filter) {
                SyncQueueFilter.ALL -> queue
                SyncQueueFilter.PENDING -> pending
                SyncQueueFilter.FAILED -> failed
                SyncQueueFilter.DONE -> queue.filter { it.status == QueueStatus.COMPLETED }
            }
            Tuple5(account, settings, queue, filtered, isSyncing)
        },
        combine(
            syncRepository.observeSyncProgress(),
            activityLogRepository.observeRecentLogs(),
            _driveQuota.asStateFlow(),
            _driveFolderMetrics.asStateFlow(),
            _appStorageTotalLocal.asStateFlow()
        ) { progress, logs, quota, folderMetrics, appStorageBytes ->
            Tuple5(progress, logs, quota, folderMetrics, appStorageBytes)
        },
        combine(
            _isRefreshing.asStateFlow(),
            combine(
                _showSignOutDialog.asStateFlow(),
                _showDisconnectDriveDialog.asStateFlow(),
                _showAllowMobileDataDialog.asStateFlow()
            ) { signOut, disconnect, mobile -> Triple(signOut, disconnect, mobile) },
            _selectedFileForDetails.asStateFlow(),
            _selectedQueueItem.asStateFlow()
        ) { refreshing, dialogs, fileDetails, queueItem ->
            val (signOutDlg, disconnectDlg, mobileDlg) = dialogs
            Tuple6(refreshing, signOutDlg, disconnectDlg, mobileDlg, fileDetails, queueItem)
        }
    ) { (account, settings, allQueue, filteredQueue, isSyncing),
        (progress, logs, quota, folderMetrics, appStorageBytes),
        (refreshing, signOutDlg, disconnectDlg, mobileDlg, fileDetails, queueItem) ->

        val offline = !isNetworkAvailable()
        val wifiOnlyRestricted = settings.wifiOnlySync && !isWifiAvailable() && !temporaryAllowMobileData
        val tokenExpired = account.isSignedIn && !account.hasDriveAccess
        val quotaFull = quota is DriveQuotaResult.Loaded && quota.limitBytes != null && quota.usedBytes >= quota.limitBytes

        val pending = allQueue.filter { it.status == QueueStatus.PENDING || it.status == QueueStatus.RUNNING }
        val failed = allQueue.filter { it.status == QueueStatus.FAILED }

        val status = when {
            !account.isSignedIn -> CloudSyncStatus.NotConnected
            tokenExpired -> CloudSyncStatus.TokenExpired
            isSyncing -> CloudSyncStatus.Syncing(
                completedCount = progress.first,
                totalCount = progress.second.coerceAtLeast(1)
            )
            failed.isNotEmpty() -> CloudSyncStatus.Failed(failed.size)
            offline -> CloudSyncStatus.Waiting(isOffline = true, isWifiOnlyRestricted = false)
            wifiOnlyRestricted -> CloudSyncStatus.Waiting(isOffline = false, isWifiOnlyRestricted = true)
            else -> CloudSyncStatus.UpToDate(settings.lastSyncAt)
        }

        CloudUiState(
            account = account,
            settings = settings,
            syncStatus = status,
            pendingCount = pending.size,
            failedCount = failed.size,
            allQueueItems = allQueue,
            filteredQueueItems = filteredQueue,
            selectedQueueFilter = _selectedFilter.value,
            isOffline = offline,
            isTokenExpired = tokenExpired,
            isDriveQuotaFull = quotaFull,
            driveQuota = quota,
            driveFolderFileCount = folderMetrics.first,
            driveFolderSizeBytes = folderMetrics.second,
            appStorageTotalLocalBytes = appStorageBytes,
            recentActivityLogs = logs,
            isRefreshing = refreshing,
            showSignOutDialog = signOutDlg,
            showDisconnectDriveDialog = disconnectDlg,
            showAllowMobileDataDialog = mobileDlg,
            selectedFileForDetails = fileDetails,
            selectedQueueItem = queueItem
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CloudUiState()
    )

    init {
        refreshMetrics()
    }

    fun selectQueueFilter(filter: SyncQueueFilter) {
        _selectedFilter.value = filter
    }

    fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoSyncEnabled(enabled)
            val settings = settingsRepository.observeSettings().first()
            syncRepository.schedulePeriodicSync(enabled, settings.wifiOnlySync)
        }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setWifiOnlySync(enabled)
            val settings = settingsRepository.observeSettings().first()
            if (settings.autoSyncEnabled) {
                syncRepository.schedulePeriodicSync(true, enabled)
            }
        }
    }

    fun onPrimaryStatusAction() {
        val current = uiState.value
        when (current.syncStatus) {
            is CloudSyncStatus.Syncing -> cancelSync()
            is CloudSyncStatus.UpToDate -> if (current.pendingCount > 0) syncNow()
            is CloudSyncStatus.Waiting -> {
                if (current.isOffline) {
                    viewModelScope.launch {
                        _events.emit(CloudEvent.ShowMessage("You are offline. Cannot sync right now."))
                    }
                } else if (current.settings.wifiOnlySync && !isWifiAvailable()) {
                    _showAllowMobileDataDialog.value = true
                } else {
                    syncNow()
                }
            }
            is CloudSyncStatus.Failed -> retryAllFailed()
            is CloudSyncStatus.NotConnected -> Unit // Connect Drive triggered via auth launcher
            is CloudSyncStatus.TokenExpired -> Unit // Re-sign-in triggered via auth launcher
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            when (val res = syncLibraryUseCase()) {
                is AppResult.Success -> {
                    refreshMetrics()
                    _events.emit(CloudEvent.ShowMessage("Sync completed"))
                }
                is AppResult.Error -> {
                    _events.emit(CloudEvent.ShowMessage(res.failure.message))
                }
            }
        }
    }

    fun cancelSync() {
        viewModelScope.launch {
            syncRepository.cancelSyncWork()
            _events.emit(CloudEvent.ShowMessage("Sync canceled"))
        }
    }

    fun allowMobileDataOnceAndSync() {
        _showAllowMobileDataDialog.value = false
        temporaryAllowMobileData = true
        syncNow()
    }

    fun dismissAllowMobileDataDialog() {
        _showAllowMobileDataDialog.value = false
    }

    fun retryItem(queueId: String) {
        viewModelScope.launch { syncRepository.retryItem(queueId) }
    }

    fun retryAllFailed() {
        viewModelScope.launch { syncRepository.retryAllFailed() }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isRefreshing.value = true
            refreshMetrics()
            val account = authRepository.observeAccount().first()
            if (account.isSignedIn && account.hasDriveAccess && isNetworkAvailable()) {
                syncLibraryUseCase()
            }
            _isRefreshing.value = false
        }
    }

    fun requestSignOut() {
        _showSignOutDialog.value = true
    }

    fun dismissSignOutDialog() {
        _showSignOutDialog.value = false
    }

    fun confirmSignOut() {
        _showSignOutDialog.value = false
        viewModelScope.launch {
            activityLogRepository.logEvent(ActivityLogType.SIGN_OUT, "log_sign_out")
            authRepository.signOut()
            refreshMetrics()
            _events.emit(CloudEvent.ShowMessage("Signed out"))
        }
    }

    fun requestDisconnectDrive() {
        _showDisconnectDriveDialog.value = true
    }

    fun dismissDisconnectDriveDialog() {
        _showDisconnectDriveDialog.value = false
    }

    fun confirmDisconnectDrive() {
        _showDisconnectDriveDialog.value = false
        viewModelScope.launch {
            activityLogRepository.logEvent(ActivityLogType.DISCONNECT, "log_disconnect")
            authRepository.disconnectDrive()
            refreshMetrics()
            _events.emit(CloudEvent.ShowMessage("Google Drive disconnected"))
        }
    }

    fun openAccountDetails() {
        viewModelScope.launch { _events.emit(CloudEvent.OpenAccountDetails) }
    }

    fun openActivityLog() {
        viewModelScope.launch { _events.emit(CloudEvent.OpenActivityLog) }
    }

    fun onQueueItemClicked(item: SyncQueueItem) {
        _selectedQueueItem.value = item
    }

    fun dismissQueueItemDetails() {
        _selectedQueueItem.value = null
    }

    fun dismissFileDetails() {
        _selectedFileForDetails.value = null
    }

    private fun refreshMetrics() {
        viewModelScope.launch {
            // Local app storage breakdown
            when (val breakdown = storageBreakdownUseCase()) {
                is StorageBreakdownResult.Success -> _appStorageTotalLocal.value = breakdown.totalBytes
                else -> Unit
            }

            // Google Drive Quota and Folder metrics
            val account = authRepository.observeAccount().first()
            if (account.isSignedIn && account.hasDriveAccess && isNetworkAvailable()) {
                val quota = getDriveQuotaUseCase()
                _driveQuota.value = quota

                when (val folderRes = driveClient.getOrCreateLibraryFolder()) {
                    is AppResult.Success -> {
                        when (val metricsRes = driveClient.fetchDriveFolderMetrics(folderRes.data)) {
                            is AppResult.Success -> _driveFolderMetrics.value = metricsRes.data
                            else -> Unit
                        }
                    }
                    else -> Unit
                }
            } else if (!account.isSignedIn) {
                _driveQuota.value = DriveQuotaResult.NotConnected
                _driveFolderMetrics.value = 0 to 0L
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isWifiAvailable(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private data class Tuple5<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

    private data class Tuple6<A, B, C, D, E, F>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E,
        val sixth: F
    )
}
