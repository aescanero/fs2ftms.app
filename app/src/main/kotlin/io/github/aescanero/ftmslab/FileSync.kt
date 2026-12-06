package io.github.aescanero.ftmslab

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import io.github.aescanero.ftmslab.data.SyncEngine
import io.github.aescanero.ftmslab.protocol.DemoWorkout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SyncState(
    /** Nombre del fichero elegido; null si la sincronización no está configurada. */
    val fileName: String? = null,
    val running: Boolean = false,
    val lastSyncAtMs: Long? = null,
    val received: Int = 0,
    val sent: Int = 0,
    /** Sesiones que hay en el fichero tras la última sincronización. */
    val fileSessions: Int = 0,
    /** Comparación de depuración en curso. */
    val checking: Boolean = false,
    /** Informe técnico (en inglés) de la última comparación entre la base local y el fichero. */
    val report: String? = null,
    /** Mensaje técnico del último fallo (en inglés), o null. */
    val error: String? = null,
)

/**
 * Sincronización con un fichero SQLite elegido por el usuario con el selector de Android (Storage
 * Access Framework). Si el fichero está en Google Drive, la app de Drive es la que lo sube y lo baja:
 * esta app no se conecta a Internet ni necesita credenciales propias.
 */
class FileSync(private val context: Context, private val container: AppContainer) {
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(
        SyncState(
            fileName = prefs.getString(KEY_NAME, null)?.takeIf { prefs.getString(KEY_URI, null) != null },
            lastSyncAtMs = prefs.getLong(KEY_LAST, 0).takeIf { it > 0 },
        ),
    )
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private val uri: Uri? get() = prefs.getString(KEY_URI, null)?.let(Uri::parse)

    fun setFile(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            .onFailure { container.eventLog.add("Sync", "Persistable permission not granted: ${it.message}") }
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: uri.toString()
        prefs.edit().putString(KEY_URI, uri.toString()).putString(KEY_NAME, name).remove(KEY_LAST).apply()
        _state.value = SyncState(fileName = name)
        request()
    }

    fun clear() {
        uri?.let { current ->
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.releasePersistableUriPermission(current, flags) }
        }
        prefs.edit().clear().apply()
        _state.value = SyncState()
    }

    /** Lanza una sincronización en segundo plano si hay fichero configurado. */
    fun request() {
        if (uri == null) return
        container.scope.launch(Dispatchers.IO) { sync() }
    }

    private suspend fun sync() = mutex.withLock {
        val target = uri ?: return@withLock
        _state.update { it.copy(running = true, error = null) }
        val resolver = context.contentResolver
        val temp = File(context.cacheDir, "sync.db")
        try {
            deleteTemp(temp)
            val input = resolver.openInputStream(target) ?: error("Cannot read the sync file")
            input.use { source -> temp.outputStream().use { source.copyTo(it) } }
            val readBytes = temp.length()
            // Un fichero vacío es uno recién creado: SQLite lo inicializa.
            if (temp.length() == 0L) {
                temp.delete()
            } else {
                check(SyncEngine.isSqlite(temp)) { "The chosen file is not an FTMS Lab database" }
            }
            val result = SyncEngine(container.dao).sync(temp, container.profiles.rows(), DemoWorkout.NAME)
            container.profiles.replaceAll(result.profiles)
            val output = runCatching { resolver.openOutputStream(target, "wt") }.getOrNull()
                ?: resolver.openOutputStream(target, "w")
                ?: error("Cannot write the sync file")
            output.use { sink -> temp.inputStream().use { it.copyTo(sink) } }

            // Las sesiones traídas de otro dispositivo también se guardan en el Health Connect de este.
            if (container.settings.value.healthConnect) {
                result.receivedSessionIds.forEach { id ->
                    val session = container.dao.session(id) ?: return@forEach
                    if (container.healthConnect.write(session, container.dao.samples(id))) {
                        container.dao.setHealthConnectAt(id, System.currentTimeMillis())
                    }
                }
            }
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST, now).apply()
            container.eventLog.add(
                "Sync",
                "Synced $target: read $readBytes bytes with ${result.remoteBefore} sessions; " +
                    "${result.received} received, ${result.sent} sent, ${result.fileSessions} in file",
            )
            _state.update {
                it.copy(lastSyncAtMs = now, received = result.received, sent = result.sent, fileSessions = result.fileSessions)
            }
        } catch (e: Exception) {
            val message = e.message ?: e.javaClass.simpleName
            container.eventLog.add("Sync", "Sync failed: $message")
            _state.update { it.copy(error = message) }
        } finally {
            deleteTemp(temp)
            _state.update { it.copy(running = false) }
        }
    }

    /** Compara la base local con el fichero sin escribir en ninguno y deja el informe en el estado. */
    fun check() {
        val target = uri ?: return
        container.scope.launch(Dispatchers.IO) {
            mutex.withLock {
                _state.update { it.copy(checking = true) }
                val temp = File(context.cacheDir, "check.db")
                val report = try {
                    deleteTemp(temp)
                    buildReport(target, temp)
                } catch (e: Exception) {
                    "Check failed: ${e.javaClass.simpleName}: ${e.message}"
                } finally {
                    deleteTemp(temp)
                }
                container.eventLog.add("Sync check", report)
                _state.update { it.copy(checking = false, report = report) }
            }
        }
    }

    private suspend fun buildReport(target: Uri, temp: File): String {
        val resolver = context.contentResolver
        val out = StringBuilder()
        fun line(text: String) = out.append(text).append('\n')
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
        fun stamp(ms: Long?) = ms?.takeIf { it > 0 }?.let { time.format(Date(it)) } ?: "-"
        fun keyTime(key: String) = key.toLongOrNull()?.let(::stamp) ?: key

        line("File: $target")
        val permission = resolver.persistedUriPermissions.firstOrNull { it.uri == target }
        line("Persisted permission: " + (permission?.let { "read=${it.isReadPermission} write=${it.isWritePermission}" } ?: "none"))
        runCatching {
            resolver.query(target, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    fun column(name: String) = c.getColumnIndex(name).takeIf { it >= 0 && !c.isNull(it) }
                    column(OpenableColumns.DISPLAY_NAME)?.let { line("Provider name: ${c.getString(it)}") }
                    column(OpenableColumns.SIZE)?.let { line("Provider size: ${c.getLong(it)} bytes") }
                    column(DocumentsContract.Document.COLUMN_LAST_MODIFIED)?.let { line("Provider modified: ${stamp(c.getLong(it))}") }
                    column(DocumentsContract.Document.COLUMN_FLAGS)?.let { line("Provider flags: 0x" + Integer.toHexString(c.getInt(it))) }
                    column(DocumentsContract.Document.COLUMN_MIME_TYPE)?.let { line("Provider mime: ${c.getString(it)}") }
                }
            }
        }.onFailure { line("Provider query failed: ${it.message}") }

        val input = resolver.openInputStream(target) ?: error("Cannot read the sync file")
        input.use { source -> temp.outputStream().use { source.copyTo(it) } }
        line("Read: ${temp.length()} bytes")
        val readable = temp.length() == 0L || SyncEngine.isSqlite(temp)
        line("SQLite header: " + if (temp.length() == 0L) "empty file" else if (readable) "ok" else "NOT SQLITE")
        if (!readable) return out.toString()

        val report = SyncEngine(container.dao).compare(temp, container.profiles.rows(), DemoWorkout.NAME)
        line("Format: ${report.format ?: "-"} · tables: ${report.tables.joinToString().ifEmpty { "-" }}")
        line("Last sync here: ${stamp(prefs.getLong(KEY_LAST, 0))}")
        line("")
        line("Sessions: local ${report.localSessions.size}, file ${report.remoteSessions.size} (${report.remoteSamples.values.sum()} samples)")
        val shared = report.localSessions.keys intersect report.remoteSessions.keys
        line("  in both: ${shared.size}, equal: ${shared.count { report.localSessions[it] == report.remoteSessions[it] }}")
        fun list(title: String, keys: Collection<String>, detail: (String) -> String = { "" }) {
            line("  $title: ${keys.size}")
            keys.sorted().take(MAX_LISTED).forEach { line("    ${keyTime(it)}${detail(it)}") }
            if (keys.size > MAX_LISTED) line("    ...")
        }
        val plan = report.sessionPlan
        list("only here, to send", plan.toRemote - report.remoteSessions.keys)
        list("only in file, to receive", plan.toLocal - report.localSessions.keys) { " (${report.remoteSamples[it] ?: 0} samples)" }
        list("newer here", plan.toRemote intersect report.remoteSessions.keys) { " here ${stamp(report.localSessions[it])} file ${stamp(report.remoteSessions[it])}" }
        list("newer in file", plan.toLocal intersect report.localSessions.keys) { " here ${stamp(report.localSessions[it])} file ${stamp(report.remoteSessions[it])}" }
        list("deleted, remove here", plan.deleteLocal)
        list("deleted, remove from file", plan.deleteRemote)
        val noSamples = report.remoteSessions.keys.filter { (report.remoteSamples[it] ?: 0) == 0 }
        list("in file without samples", noSamples)
        line("")
        val profiles = report.profilePlan
        line("Machines: local ${report.localProfiles.size}, file ${report.remoteProfiles.size}")
        line("  to send: ${profiles.toRemote.size}, to receive: ${profiles.toLocal.size}, to delete here: ${profiles.deleteLocal.size}, from file: ${profiles.deleteRemote.size}")
        line("Tombstones: local ${report.localTombstones}, file ${report.remoteTombstones}")
        return out.toString().trimEnd()
    }

    /** Borra la copia temporal y los ficheros auxiliares de SQLite que pudieran quedar. */
    private fun deleteTemp(temp: File) {
        listOf("", "-journal", "-wal", "-shm").forEach { File(temp.path + it).delete() }
    }

    private companion object {
        const val KEY_URI = "uri"
        const val KEY_NAME = "fileName"
        const val KEY_LAST = "lastSyncAtMs"
        const val MAX_LISTED = 20
    }
}
