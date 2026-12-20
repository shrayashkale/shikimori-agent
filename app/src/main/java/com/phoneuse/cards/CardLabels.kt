package com.phoneuse.cards

import com.phoneuse.i18n.tr

/** The digest card groups this app names itself; [id] is the stable name. */
enum class DigestBucket(val id: String) {
    REPLY("reply"),
    MONEY("money"),
    ARRIVAL("arrival"),
    OTHER("other"),
    ;

    fun label(): String = when (this) {
        REPLY -> tr("Needs a reply", "답장 필요")
        MONEY -> tr("Money", "돈")
        ARRIVAL -> tr("Parcels", "택배")
        OTHER -> tr("Everything else", "나머지")
    }

    companion object {
        fun of(id: String?): DigestBucket? = entries.firstOrNull { it.id == id }
    }
}
