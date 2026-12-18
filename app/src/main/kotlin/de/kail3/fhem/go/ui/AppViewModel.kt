package de.kail3.fhem.go.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.kail3.fhem.go.core.data.device.DeviceRepository
import de.kail3.fhem.go.core.data.device.IconRepository
import de.kail3.fhem.go.core.data.session.ConnectionProblem
import de.kail3.fhem.go.core.data.session.SessionManager
import de.kail3.fhem.go.core.model.CertificateInfo
import de.kail3.fhem.go.core.model.ConnectionState
import de.kail3.fhem.go.core.model.DeviceOutline
import de.kail3.fhem.go.core.model.FhemIconImage
import de.kail3.fhem.go.core.model.Instance
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** State of the app shell: instances, the active one and its connection. */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val sessions: SessionManager,
    private val icons: IconRepository,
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

    /** Connects again; in manual mode, loads the devices again. */
    fun reconnectNow() = sessions.reconnectNow()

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
