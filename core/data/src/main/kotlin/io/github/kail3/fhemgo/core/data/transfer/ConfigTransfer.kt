package io.github.kail3.fhemgo.core.data.transfer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.kail3.fhemgo.core.data.credential.CredentialStore
import io.github.kail3.fhemgo.core.data.database.AppDatabase
import io.github.kail3.fhemgo.core.data.database.DashboardEntity
import io.github.kail3.fhemgo.core.data.database.DashboardTileEntity
import io.github.kail3.fhemgo.core.data.database.RoomColorEntity
import io.github.kail3.fhemgo.core.data.instance.InstanceRepository
import io.github.kail3.fhemgo.core.data.settings.AppSettings
import io.github.kail3.fhemgo.core.data.settings.ConnectionMode
import io.github.kail3.fhemgo.core.model.Endpoint
import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Export and import of the configuration as an encrypted file (INS-08,
 * docs/04-security.md, 4.5): instances with their addresses, room colours,
 * dashboards, the app settings and, if wanted, the passwords.
 */
@Singleton
class ConfigTransfer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val instances: InstanceRepository,
    private val credentials: CredentialStore,
    private val settings: AppSettings,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    /**
     * Writes the configuration to [target], encrypted with [password]. If
     * that fails, [target] is deleted: Android's file dialog has already
     * created it, and an empty or half-written file would only confuse.
     *
     * @throws IOException if the file cannot be written.
     */
    suspend fun export(target: Uri, password: CharArray, includePasswords: Boolean): ExportResult = try {
        val (file, result) = exportBytes(password, includePasswords)
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openOutputStream(target, "wt")
                ?: throw IOException("Cannot open $target")
            stream.use { it.write(file) }
        }
        result
    } catch (e: Exception) {
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
        }
        throw e
    }

    /**
     * Adds the instances of the export file at [source]; an instance whose
     * address already exists is skipped.
     *
     * @throws TransferException if the file cannot be decrypted or read.
     * @throws IOException if the file cannot be opened.
     */
    suspend fun import(source: Uri, password: CharArray, applySettings: Boolean): ImportResult {
        val file = withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openInputStream(source)
                ?: throw IOException("Cannot open $source")
            stream.use { it.readLimited(TransferFile.MAX_SIZE) }
        }
        return importBytes(file, password, applySettings)
    }

    internal suspend fun exportBytes(
        password: CharArray,
        includePasswords: Boolean,
        iterations: Int = TransferFile.DEFAULT_ITERATIONS,
    ): Pair<ByteArray, ExportResult> {
        require(password.size >= MIN_PASSWORD_LENGTH) { "Export password too short" }
        val list = instances.observeInstances().first()
        var passwords = 0
        val exported = list.map { instance ->
            val secret = if (includePasswords) credentials.loadPassword(instance.id) else null
            if (secret != null) passwords++
            instance.toTransfer(secret?.let { chars -> String(chars).also { chars.fill('\u0000') } })
        }
        val content = TransferContent(
            app = appVersion(),
            created = Instant.now().toString(),
            settings = currentSettings(),
            instances = exported,
        )
        val plaintext = json.encodeToString(TransferContent.serializer(), content).toByteArray(Charsets.UTF_8)
        val file = withContext(Dispatchers.Default) {
            try {
                TransferFile.encrypt(plaintext, password, iterations)
            } finally {
                plaintext.fill(0)
            }
        }
        return file to ExportResult(instances = exported.size, passwords = passwords)
    }

    internal suspend fun importBytes(file: ByteArray, password: CharArray, applySettings: Boolean): ImportResult {
        val plaintext = withContext(Dispatchers.Default) { TransferFile.decrypt(file, password) }
        val content = try {
            json.decodeFromString(TransferContent.serializer(), plaintext.toString(Charsets.UTF_8))
        } catch (_: SerializationException) {
            throw TransferException(TransferException.Reason.Damaged)
        } catch (_: IllegalArgumentException) {
            throw TransferException(TransferException.Reason.Damaged)
        } finally {
            plaintext.fill(0)
        }
        if (content.format > TransferContent.FORMAT) throw TransferException(TransferException.Reason.NewerVersion)

        val known = instances.observeInstances().first()
            .flatMap { it.endpoints }
            .mapTo(mutableSetOf()) { it.url.addressKey() }
        var nextSortOrder = (database.instanceDao().observeAll().first().maxOfOrNull { it.sortOrder } ?: -1) + 1
        var imported = 0
        var skipped = 0
        for (instance in content.instances) {
            val endpoints = instance.endpoints.filter { it.url.isNotBlank() }
            if (endpoints.isEmpty() || endpoints.any { it.url.addressKey() in known }) {
                skipped++
                continue
            }
            val id = InstanceId(UUID.randomUUID().toString())
            write(id, instance.copy(endpoints = endpoints), nextSortOrder++)
            instance.password?.let { secret ->
                val chars = secret.toCharArray()
                try {
                    credentials.savePassword(id, chars)
                } finally {
                    chars.fill('\u0000')
                }
            }
            endpoints.mapTo(known) { it.url.addressKey() }
            imported++
        }
        val settingsApplied = applySettings && content.settings != null
        if (settingsApplied) apply(content.settings)
        return ImportResult(imported = imported, skipped = skipped, settingsApplied = settingsApplied)
    }

    /** The instance, its room colours and its dashboards in one transaction, all with new IDs. */
    private suspend fun write(id: InstanceId, instance: TransferInstance, sortOrder: Int) = database.withTransaction {
        instances.save(instance.toModel(id), sortOrder)
        val colors = database.roomColorDao()
        instance.roomColors.forEach { (room, color) -> colors.upsert(RoomColorEntity(id.value, room, color)) }
        val dashboards = database.dashboardDao()
        // At most one start page per instance (DSH-03).
        val start = instance.dashboards.indexOfFirst { it.isStart }
        instance.dashboards.forEachIndexed { position, dashboard ->
            val dashboardId = UUID.randomUUID().toString()
            dashboards.insert(DashboardEntity(dashboardId, id.value, dashboard.name, position, position == start))
            dashboard.tiles.forEachIndexed { index, tile ->
                dashboards.insert(
                    DashboardTileEntity(
                        id = UUID.randomUUID().toString(),
                        dashboardId = dashboardId,
                        kind = tile.kind,
                        reference = tile.reference,
                        options = tile.options,
                        position = index,
                        width = tile.width,
                        height = tile.height,
                    ),
                )
            }
        }
    }

    private suspend fun Instance.toTransfer(password: String?): TransferInstance {
        val dashboards = database.dashboardDao()
        return TransferInstance(
            name = name,
            color = color,
            icon = icon,
            endpoints = endpoints.map {
                TransferEndpoint(it.url, it.priority, it.certificatePins, it.trustUserAuthorities)
            },
            username = username,
            fhemWebName = fhemWebName,
            password = password,
            roomColors = database.roomColorDao().observe(id.value).first().associate { it.room to it.color },
            dashboards = dashboards.dashboards(id.value).map { dashboard ->
                TransferDashboard(
                    name = dashboard.name,
                    isStart = dashboard.isStart,
                    tiles = dashboards.tiles(dashboard.id).map {
                        TransferTile(it.kind, it.reference, it.options, it.width, it.height)
                    },
                )
            },
        )
    }

    private fun TransferInstance.toModel(id: InstanceId) = Instance(
        id = id,
        name = name,
        color = color,
        icon = icon,
        endpoints = endpoints.map { Endpoint(it.url, it.priority, it.certificatePins, it.trustUserAuthorities) },
        username = username,
        fhemWebName = fhemWebName,
    )

    private fun currentSettings() = TransferSettings(
        showHiddenDevices = settings.showHiddenDevices.value,
        appStyleControls = settings.appStyleControls.value,
        dynamicColor = settings.dynamicColor.value,
        chartAxisPanels = settings.chartAxisPanels.value,
        connectionMode = settings.connectionMode.value.word,
    )

    private fun apply(imported: TransferSettings) {
        imported.showHiddenDevices?.let(settings::setShowHiddenDevices)
        imported.appStyleControls?.let(settings::setAppStyleControls)
        imported.dynamicColor?.let(settings::setDynamicColor)
        imported.chartAxisPanels?.let(settings::setChartAxisPanels)
        ConnectionMode.entries.firstOrNull { it.word == imported.connectionMode }?.let(settings::setConnectionMode)
    }

    private fun appVersion(): String? = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()

    companion object {
        /** The export password needs at least this many characters (docs/04-security.md, 4.5). */
        const val MIN_PASSWORD_LENGTH = 12

        /** Suggested file name extension. */
        const val FILE_EXTENSION = "fhemgo"
    }
}

/** What the export wrote. */
data class ExportResult(val instances: Int, val passwords: Int)

/** What the import added: [skipped] counts instances whose address already existed. */
data class ImportResult(val imported: Int, val skipped: Int, val settingsApplied: Boolean)

/** The same address, whatever the case of scheme and host or a trailing slash. */
private fun String.addressKey(): String = trim().trimEnd('/').lowercase()

private val ConnectionMode.word: String
    get() = when (this) {
        ConnectionMode.Live -> "live"
        ConnectionMode.LiveOnUnmetered -> "live_unmetered"
        ConnectionMode.Manual -> "manual"
    }

/** Reads at most [limit] bytes; a longer stream is refused as too large. */
private fun InputStream.readLimited(limit: Int): ByteArray {
    val bytes = readNBytes(limit + 1)
    if (bytes.size > limit) throw TransferException(TransferException.Reason.TooLarge)
    return bytes
}
