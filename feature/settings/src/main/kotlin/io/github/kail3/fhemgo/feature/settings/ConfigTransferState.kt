package io.github.kail3.fhemgo.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.data.transfer.ConfigTransfer
import java.time.LocalDate

/** The export file has no MIME type of its own; Android keeps the name as given. */
private const val EXPORT_MIME_TYPE = "application/octet-stream"

/**
 * The export and import of the configuration (INS-08) as one flow for the
 * whole app. Screens only start it; [ConfigTransferDialogs] shows its
 * dialogs once at the root of the app, so they stay open while the screen
 * below them changes, e.g. when an import ends the welcome screen.
 */
@Stable
class ConfigTransferState internal constructor(
    internal val viewModel: TransferViewModel,
    exportDialog: MutableState<Boolean>,
    private val createFile: ActivityResultLauncher<String>,
    private val openFile: ActivityResultLauncher<Array<String>>,
) {
    internal var exportDialogOpen by exportDialog

    /** Opens the export dialog. */
    fun startExport() {
        exportDialogOpen = true
    }

    /** Opens Android's file dialog to choose an export file. */
    fun startImport() {
        openFile.launch(arrayOf("*/*"))
    }

    /** Keeps the password until Android's file dialog has created the file. */
    internal fun export(password: CharArray, includePasswords: Boolean) {
        exportDialogOpen = false
        viewModel.prepareExport(password, includePasswords)
        createFile.launch("fhem-go-${LocalDate.now()}.${ConfigTransfer.FILE_EXTENSION}")
    }
}

/** Call it once, at the root of the app, and show [ConfigTransferDialogs] there as well. */
@Composable
fun rememberConfigTransferState(viewModel: TransferViewModel = hiltViewModel()): ConfigTransferState {
    val exportDialog = rememberSaveable { mutableStateOf(false) }
    val createFile = rememberLauncherForActivityResult(CreateDocument(EXPORT_MIME_TYPE), viewModel::export)
    val openFile = rememberLauncherForActivityResult(OpenDocument(), viewModel::chooseImport)
    return remember(viewModel, exportDialog, createFile, openFile) {
        ConfigTransferState(viewModel, exportDialog, createFile, openFile)
    }
}

/** The export dialog, the import dialog, the progress and the result, above every screen. */
@Composable
fun ConfigTransferDialogs(state: ConfigTransferState) {
    val step by state.viewModel.step.collectAsStateWithLifecycle()
    if (state.exportDialogOpen) {
        ExportDialog(onExport = state::export, onDismiss = { state.exportDialogOpen = false })
    }
    TransferDialogs(step = step, onImport = state.viewModel::import, onDismiss = state.viewModel::dismiss)
}
