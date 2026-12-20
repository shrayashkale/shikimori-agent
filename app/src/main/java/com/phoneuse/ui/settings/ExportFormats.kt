package com.phoneuse.ui.settings

import com.phoneuse.chat.Attachment
import com.phoneuse.chat.AttachmentKind
import com.phoneuse.chat.ChatExport
import com.phoneuse.chat.ChatMessage
import com.phoneuse.chat.Conversation
import com.phoneuse.chat.MessageRole
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** "대화 내보내기": the file kind. */
enum class ExportFormat(val extension: String, val mime: String) {
    JSON("json", "application/json"),
    MARKDOWN("md", "text/markdown"),
    TEXT("txt", "text/plain"),
}

/** Which conversations: everything, or what was said in the last [days]. */
enum class ExportRange(val days: Int?) { ALL(null), LAST_7(7), LAST_30(30) }

data class ExportOptions(val format: ExportFormat = ExportFormat.JSON, val range: ExportRange = ExportRange.ALL, val attachments: Boolean = false)

/**
 * A finished export: its file name and type, and [writeTo], which writes it. A ZIP with attachments is streamed
 * into the output as it is written (photos are read from their files one by one), never held in memory whole.
 */
class ExportFile(val name: String, val mime: String, private val write: (OutputStream) -> Unit) {
    fun writeTo(out: OutputStream) = write(out)

    /** The whole file in memory (tests and small files only). */
    val bytes: ByteArray get() = ByteArrayOutputStream().also { writeTo(it) }.toByteArray()
}

/**
 * Builds the export of the settings page. JSON is [ChatExport.json]'s shape; Markdown and text are for reading.
 * With attachments, the result is a ZIP of the chat file and an `attachments/` folder (photos, and the text taken
 * from attached files), which the chat file points to.
 */
object ExportFormats {
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    /** Keeps messages said since the range's start; conversations left empty go. */
    fun select(all: List<Pair<Conversation, List<ChatMessage>>>, range: ExportRange, now: Long): List<Pair<Conversation, List<ChatMessage>>> {
        val days = range.days ?: return all
        val since = now - days * 24L * 60 * 60 * 1000
        return all.mapNotNull { (c, messages) ->
            val kept = messages.filter { it.createdAt >= since }
            if (kept.isEmpty()) null else c to kept
        }
    }

    /** The path an attachment takes inside the ZIP. */
    fun attachmentPath(a: Attachment): String {
        val base = (a.name ?: a.file?.let { File(it).name } ?: a.kind.name.lowercase()).replace(Regex("[^\\p{L}\\p{N}._-]+"), "_").take(60)
        val ext = when {
            a.kind == AttachmentKind.TEXT -> ".txt"
            base.contains('.') -> ""
            else -> ".jpg"
        }
        return "attachments/${a.id.take(8)}-$base$ext"
    }

    private fun role(m: ChatMessage): String = when (m.role) {
        MessageRole.USER -> com.phoneuse.i18n.tr("You", "나")
        else -> "OpenPhoneUse"
    }

    private fun time(ms: Long, zone: ZoneId) = stamp.withZone(zone).format(Instant.ofEpochMilli(ms))

    fun markdown(conversations: List<Pair<Conversation, List<ChatMessage>>>, attachments: Boolean, exportedAt: Long, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append("# OpenPhoneUse\n\n")
        append("_").append(time(exportedAt, zone)).append("_\n")
        for ((c, messages) in conversations) {
            append("\n## ").append(c.title.ifBlank { "—" }).append("\n")
            for (m in messages) {
                append("\n**").append(role(m)).append("** · ").append(time(m.createdAt, zone)).append("\n\n")
                append(m.text.trim()).append("\n")
                if (m.steps.isNotEmpty()) {
                    append("\n")
                    m.steps.forEach { append("- ").append(it.text.replace('\n', ' ')).append("\n") }
                }
                if (attachments) for (a in m.attachments) {
                    val path = attachmentPath(a)
                    val label = a.name ?: File(path).name
                    if (a.kind == AttachmentKind.IMAGE) append("\n![").append(label).append("](").append(path).append(")\n")
                    else append("\n[").append(label).append("](").append(path).append(")\n")
                }
            }
        }
    }

    fun text(conversations: List<Pair<Conversation, List<ChatMessage>>>, attachments: Boolean, exportedAt: Long, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append("OpenPhoneUse · ").append(time(exportedAt, zone)).append("\n")
        for ((c, messages) in conversations) {
            append("\n==== ").append(c.title.ifBlank { "—" }).append(" ====\n")
            for (m in messages) {
                append("\n[").append(time(m.createdAt, zone)).append("] ").append(role(m)).append("\n")
                append(m.text.trim()).append("\n")
                m.steps.forEach { append("  · ").append(it.text.replace('\n', ' ')).append("\n") }
                if (attachments) m.attachments.forEach { append("  + ").append(attachmentPath(it)).append("\n") }
            }
        }
    }

    /**
     * The export file. [attachmentFile] finds an image attachment's stored file (null when it is gone). Without
     * [ExportOptions.attachments], attachments are left out of the chat file as well.
     */
    fun build(
        all: List<Pair<Conversation, List<ChatMessage>>>,
        options: ExportOptions,
        now: Long,
        attachmentFile: (Attachment) -> File?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ExportFile {
        val picked = select(all, options.range, now).let { list ->
            if (options.attachments) list else list.map { (c, ms) -> c to ms.map { it.copy(attachments = emptyList()) } }
        }
        val body = when (options.format) {
            ExportFormat.JSON -> ChatExport.json(picked, now, attachmentPath = if (options.attachments) { a: Attachment -> attachmentPath(a) } else null)
            ExportFormat.MARKDOWN -> markdown(picked, options.attachments, now, zone)
            ExportFormat.TEXT -> text(picked, options.attachments, now, zone)
        }
        val base = ChatExport.fileName(now, zone).removeSuffix(".json")
        val withFiles = picked.flatMap { it.second }.flatMap { it.attachments }
        if (!options.attachments || withFiles.isEmpty()) {
            val bytes = body.toByteArray()
            return ExportFile("$base.${options.format.extension}", options.format.mime) { it.write(bytes) }
        }
        return ExportFile("$base.zip", "application/zip") { out ->
            // Not closed here: the caller owns [out]; finish() writes the ZIP's directory.
            val zip = ZipOutputStream(out)
            zip.putNextEntry(ZipEntry("chats.${options.format.extension}"))
            zip.write(body.toByteArray())
            zip.closeEntry()
            val written = HashSet<String>()
            for (a in withFiles) {
                val path = attachmentPath(a)
                if (path in written) continue
                when (a.kind) {
                    AttachmentKind.TEXT -> {
                        val text = a.text ?: continue
                        zip.putNextEntry(ZipEntry(path))
                        zip.write(text.toByteArray())
                    }
                    AttachmentKind.IMAGE -> {
                        val f = attachmentFile(a)?.takeIf { it.isFile } ?: continue
                        zip.putNextEntry(ZipEntry(path))
                        f.inputStream().use { it.copyTo(zip) }
                    }
                }
                zip.closeEntry()
                written += path
            }
            zip.finish()
            zip.flush()
        }
    }
}
