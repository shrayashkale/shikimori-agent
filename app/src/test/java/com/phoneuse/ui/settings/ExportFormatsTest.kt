package com.phoneuse.ui.settings

import com.phoneuse.chat.Attachment
import com.phoneuse.chat.AttachmentKind
import com.phoneuse.chat.ChatMessage
import com.phoneuse.chat.Conversation
import com.phoneuse.chat.MessageRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.time.ZoneOffset
import java.util.zip.ZipInputStream

class ExportFormatsTest {
    @get:Rule val dir = TemporaryFolder()

    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day
    private fun msg(id: Long, conv: Long, at: Long, text: String, attachments: List<Attachment> = emptyList(), role: MessageRole = MessageRole.USER) =
        ChatMessage(id, conv, role, text, emptyList(), at, attachments = attachments)

    private val photo = Attachment(AttachmentKind.IMAGE, file = "p1.jpg", id = "aaaaaaaa-1")
    private val note = Attachment(AttachmentKind.TEXT, name = "memo.pdf", text = "file text", id = "bbbbbbbb-2")
    private val all = listOf(
        Conversation(1, "Old", now - 40 * day) to listOf(msg(1, 1, now - 40 * day, "long ago")),
        Conversation(2, "Recent", now - day) to listOf(
            msg(2, 2, now - 20 * day, "three weeks"),
            msg(3, 2, now - day, "yesterday", listOf(photo, note)),
            msg(4, 2, now - day + 1, "answer", role = MessageRole.ASSISTANT),
        ),
    )

    @Test fun rangesKeepOnlyWhatWasSaidSinceTheirStart() {
        assertEquals(2, ExportFormats.select(all, ExportRange.ALL, now).size)
        val month = ExportFormats.select(all, ExportRange.LAST_30, now)
        assertEquals(listOf(2L), month.map { it.first.id })
        assertEquals(3, month.single().second.size)
        assertEquals(listOf(3L, 4L), ExportFormats.select(all, ExportRange.LAST_7, now).single().second.map { it.id })
    }

    @Test fun withoutAttachmentsItIsOneFileWithNoneOfThem() {
        val file = ExportFormats.build(all, ExportOptions(ExportFormat.JSON, ExportRange.ALL, attachments = false), now, { null }, ZoneOffset.UTC)
        assertTrue(file.name.endsWith(".json"))
        val text = String(file.bytes)
        assertTrue("long ago" in text)
        assertFalse("memo.pdf" in text)
    }

    @Test fun markdownAndTextAreReadable() {
        val md = String(ExportFormats.build(all, ExportOptions(ExportFormat.MARKDOWN, ExportRange.LAST_7), now, { null }, ZoneOffset.UTC).bytes)
        assertTrue(md.startsWith("# OpenPhoneUse"))
        assertTrue("## Recent" in md)
        assertFalse("long ago" in md)
        val txt = ExportFormats.build(all, ExportOptions(ExportFormat.TEXT), now, { null }, ZoneOffset.UTC)
        assertTrue(txt.name.endsWith(".txt"))
        assertTrue("==== Old ====" in String(txt.bytes))
    }

    @Test fun withAttachmentsItIsAZipTheChatFilePointsInto() {
        val image = dir.newFile("p1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val file = ExportFormats.build(all, ExportOptions(ExportFormat.MARKDOWN, ExportRange.ALL, attachments = true), now, { if (it.file == "p1.jpg") image else null }, ZoneOffset.UTC)
        assertTrue(file.name.endsWith(".zip"))
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(file.bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entries[it.name] = zip.readBytes() }
        }
        val chat = String(entries.getValue("chats.md"))
        val photoPath = ExportFormats.attachmentPath(photo)
        val notePath = ExportFormats.attachmentPath(note)
        assertTrue(photoPath in chat)
        assertTrue(notePath in chat)
        assertEquals(listOf<Byte>(1, 2, 3), entries.getValue(photoPath).toList())
        assertEquals("file text", String(entries.getValue(notePath)))
    }

    @Test fun theZipIsWrittenStraightIntoTheOutputAndTheJsonPointsToItsFiles() {
        val image = dir.newFile("p1.jpg").apply { writeBytes(ByteArray(64 * 1024) { it.toByte() }) }
        val file = ExportFormats.build(all, ExportOptions(ExportFormat.JSON, ExportRange.ALL, attachments = true), now, { if (it.file == "p1.jpg") image else null }, ZoneOffset.UTC)
        val out = java.io.ByteArrayOutputStream()
        file.writeTo(out)
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entries[it.name] = zip.readBytes() }
        }
        assertEquals(64 * 1024, entries.getValue(ExportFormats.attachmentPath(photo)).size)
        val chat = String(entries.getValue("chats.json"))
        assertTrue("attachment_files" in chat)
        assertTrue(ExportFormats.attachmentPath(photo) in chat)
        assertTrue(ExportFormats.attachmentPath(note) in chat)
        // Without attachments the JSON lists no paths.
        assertFalse("attachment_files" in String(ExportFormats.build(all, ExportOptions(ExportFormat.JSON), now, { null }, ZoneOffset.UTC).bytes))
    }
}
