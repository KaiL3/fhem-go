package io.github.kail3.fhemgo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.dashboard.DashboardRepository
import io.github.kail3.fhemgo.core.data.device.DeviceRepository
import io.github.kail3.fhemgo.core.data.device.IconRepository
import io.github.kail3.fhemgo.core.data.session.ConnectionProblem
import io.github.kail3.fhemgo.core.data.session.LocalNetworkAccess
import io.github.kail3.fhemgo.core.data.session.SessionManager
import io.github.kail3.fhemgo.core.model.CertificateInfo
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.FhemIconImage
import io.github.kail3.fhemgo.core.model.Instance
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** State of the app shell: instances, the active one and its connection. */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val sessions: SessionManager,
    private val icons: IconRepository,
    private val dashboards: DashboardRepository,
    private val localNetwork: LocalNetworkAccess,
    devices: DeviceRepository,
) : ViewModel() {

    /** Null while the instances are being read. */
    val instances: StateFlow<List<Instance>?> = sessions.instances

    val activeInstance: StateFlow<Instance?> = sessions.activeInstance

    val connectionState: StateFlow<ConnectionState> = sessions.connectionState

    val problem: StateFlow<ConnectionProblem?> = sessions.problem

    /** Since when the devices shown are not live; null while live. */
    val dataAsOf: StateFlow<Instant?> = sessions.dataAsOf

    /** The devices shown may no longer match FHEM; tiles are drawn muted. */
    val dataStale: StateFlow<Boolean> = sessions.dataStale

    /** Loaded on request: the user refreshes by pulling down or with the button. */
    val manualMode: StateFlow<Boolean> = sessions.manualMode

    /** The devices of the active instance by name, for the display names in the title bar. */
    val outlines: StateFlow<Map<String, DeviceOutline>> = devices.observeStructure()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    /** The active instance has a start dashboard: its start page is *Home*, otherwise *Rooms* (DSH-03). */
    val startsOnHome: StateFlow<Boolean> = dashboards.observeDashboards().map { list -> list.any { it.isStart } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    /** Like [startsOnHome], read right away for an instance that was just opened. */
    suspend fun readStartsOnHome(): Boolean = dashboards.observeDashboards().first().any { it.isStart }

    /** Connects again; in manual mode, loads the devices again. */
    fun reconnectNow() = sessions.reconnectNow()

    /** Reads the local network permission again; once allowed, the session connects right away. */
    fun refreshLocalNetwork() = localNetwork.refresh()

    /**
     * The user checked the certificate and trusts it, or with [viaAuthority] the
     * authority they installed that issued it; the session reconnects.
     */
    fun trustCertificate(certificate: CertificateInfo, viaAuthority: Boolean) {
        viewModelScope.launch { sessions.trustCertificate(certificate, viaAuthority) }
    }

    suspend fun icon(name: String): FhemIconImage? = icons.icon(name)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
