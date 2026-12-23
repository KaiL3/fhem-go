package io.github.kail3.fhemgo.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.transfer.ConfigTransfer
import io.github.kail3.fhemgo.core.data.transfer.TransferException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** The export and import of the configuration (INS-08); [ConfigTransferState] starts them. */
@HiltViewModel
class TransferViewModel @Inject constructor(private val configTransfer: ConfigTransfer) : ViewModel() {

    private val stepState = MutableStateFlow<TransferStep>(TransferStep.Idle)

    /** Entered in the export dialog and kept only until Android's file dialog returns. */
    private var pendingExport: PendingExport? = null

    /** Where the export or import stands; [ConfigTransferDialogs] shows dialogs for it. */
    val step: StateFlow<TransferStep> = stepState.asStateFlow()

    /** Keeps the export password until [export] gets the file chosen in Android's file dialog. */
    fun prepareExport(password: CharArray, includePasswords: Boolean) {
        pendingExport?.password?.fill('\u0000')
        pendingExport = PendingExport(password, includePasswords)
    }

    /** Writes the export to [target]; null when the user left the file dialog without choosing a file. */
    fun export(target: Uri?) {
        val pending = pendingExport ?: return
        pendingExport = null
        if (target == null) {
            pending.password.fill('\u0000')
            return
        }
        stepState.value = TransferStep.Working
        viewModelScope.launch {
            stepState.value = try {
                val result = configTransfer.export(target, pending.password, pending.includePasswords)
                TransferStep.Exported(instances = result.instances, passwords = result.passwords)
            } catch (_: IOException) {
                TransferStep.Failed(TransferProblem.WriteFailed)
            } catch (_: SecurityException) {
                TransferStep.Failed(TransferProblem.WriteFailed)
            } finally {
                pending.password.fill('\u0000')
            }
        }
    }

    /** The user chose [source] in Android's file dialog; the import dialog asks for its password. */
    fun chooseImport(source: Uri?) {
        if (source != null) stepState.value = TransferStep.ImportPassword(source)
    }

    /** Adds what the export file holds; a wrong password asks again. */
    fun import(password: CharArray, applySettings: Boolean) {
        val source = (stepState.value as? TransferStep.ImportPassword)?.source ?: return
        stepState.value = TransferStep.Working
        viewModelScope.launch {
            stepState.value = try {
                val result = configTransfer.import(source, password, applySettings)
                TransferStep.Imported(result.imported, result.skipped, result.settingsApplied)
            } catch (e: TransferException) {
                when (e.reason) {
                    TransferException.Reason.WrongPasswordOrDamaged ->
                        TransferStep.ImportPassword(source, wrongPassword = true, applySettings = applySettings)
                    TransferException.Reason.NotAnExport -> TransferStep.Failed(TransferProblem.NotAnExport)
                    TransferException.Reason.NewerVersion -> TransferStep.Failed(TransferProblem.NewerVersion)
                    TransferException.Reason.TooLarge -> TransferStep.Failed(TransferProblem.TooLarge)
                    TransferException.Reason.Damaged -> TransferStep.Failed(TransferProblem.Damaged)
                }
            } catch (_: IOException) {
                TransferStep.Failed(TransferProblem.ReadFailed)
            } catch (_: SecurityException) {
                TransferStep.Failed(TransferProblem.ReadFailed)
            } finally {
                password.fill('\u0000')
            }
        }
    }

    /** Closes the import dialog or the result. */
    fun dismiss() {
        if (stepState.value != TransferStep.Working) stepState.value = TransferStep.Idle
    }

    override fun onCleared() {
        pendingExport?.password?.fill('\u0000')
        pendingExport = null
    }

    private class PendingExport(val password: CharArray, val includePasswords: Boolean)
}

/** The steps of the export and import that the dialogs show (docs/05-ui-ux.md, 5.3.8). */
sealed interface TransferStep {
    data object Idle : TransferStep

    /**
     * The import file is chosen; [wrongPassword] after a try whose password
     * did not fit, which keeps the choice of [applySettings].
     */
    data class ImportPassword(
        val source: Uri,
        val wrongPassword: Boolean = false,
        val applySettings: Boolean = true,
    ) : TransferStep

    /** Deriving the key and reading or writing take a moment. */
    data object Working : TransferStep

    data class Exported(val instances: Int, val passwords: Int) : TransferStep

    data class Imported(val imported: Int, val skipped: Int, val settingsApplied: Boolean) : TransferStep

    data class Failed(val problem: TransferProblem) : TransferStep
}

enum class TransferProblem { NotAnExport, NewerVersion, TooLarge, Damaged, ReadFailed, WriteFailed }
