package com.phoneuse.chat

/** A display cursor, never a source of model input or run authority. */
data class TimelineCursor(val time: Long, val id: Long) {
    constructor(message: ChatMessage) : this(message.createdAt, message.id)
}

data class Timeline(val messages: List<ChatMessage> = emptyList(), val hasOlder: Boolean = false)

internal object TimelineSql {
    const val SIZE = 40
    const val COLUMNS = "id,conversation_id,role,text,steps_json,created_at,cards_json,attachments_json"
    private const val ORDER = " ORDER BY created_at DESC,id DESC"
    private const val NEWER = "SELECT $COLUMNS FROM messages WHERE (created_at,id) >= (?,?)$ORDER"

    fun page(before: TimelineCursor?) = "SELECT $COLUMNS FROM messages" +
        (if (before == null) "" else " WHERE (created_at,id) < (?,?)") + ORDER + " LIMIT ${SIZE + 1}"

    fun window(before: TimelineCursor?) = if (before == null) page(null) else
        "SELECT * FROM ($NEWER) UNION ALL SELECT * FROM (${page(before)})$ORDER"

    fun args(before: TimelineCursor?) = if (before == null) emptyArray<String>()
        else arrayOf(before.time.toString(), before.id.toString())
}
