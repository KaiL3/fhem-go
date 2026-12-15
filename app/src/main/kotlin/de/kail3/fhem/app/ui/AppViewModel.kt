package de.kail3.fhem.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.kail3.fhem.app.core.data.device.IconRepository
import de.kail3.fhem.app.core.data.session.ConnectionProblem
import de.kail3.fhem.app.core.data.session.SessionManager
import de.kail3.fhem.app.core.model.CertificateInfo
import de.kail3.fhem.app.core.model.ConnectionState
import de.kail3.fhem.app.core.model.FhemIconImage
import de.kail3.fhem.app.core.model.Instance
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** State of the app shell: instances, the active one and its connection. */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val sessions: SessionManager,
    private val icons: IconRepository,
) : ViewModel() {

    /** Null while the instances are being read. */
    val instances: StateFlow<List<Instance>?> = sessions.instances

    val activeInstance: StateFlow<Instance?> = sessions.activeInstance

    val connectionState: StateFlow<ConnectionState> = sessions.connectionState

    val problem: StateFlow<ConnectionProblem?> = sessions.problem

    /** Since when the devices shown are not live; null while live. */
    val dataAsOf: StateFlow<Instant?> = sessions.dataAsOf

    fun reconnectNow() = sessions.reconnectNow()

    /** The user checked the certificate and trusts it; the session reconnects with the pin. */
    fun trustCertificate(certificate: CertificateInfo) {
        viewModelScope.launch { sessions.trustCertificate(certificate) }
    }

    suspend fun icon(name: String): FhemIconImage? = icons.icon(name)
}
