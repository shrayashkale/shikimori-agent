package com.phoneuse.bench

import android.app.Instrumentation
import android.os.Bundle
import android.os.SystemClock
import com.phoneuse.chat.*
import com.phoneuse.memory.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/** Offline, disposable empty emulator only. The fixture contains no user data. */
class MemoryBench : Instrumentation() {
    private var legacy = false
    override fun onCreate(arguments: Bundle?) {
        legacy = arguments?.getString("legacy") == "1"
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val report = runCatching { runBlocking { measure() } }.getOrElse { it.stackTraceToString().take(700) }
        finish(0, Bundle().apply { putString("report", report) })
    }

    private suspend fun measure(): String {
        check(android.os.Build.HARDWARE.startsWith("ranchu"))
        val db = ChatDb.get(targetContext)
        val chats = SqliteChatRepository(db)
        val store = SqliteMemoryStore(db)
        val search = SqliteConversationSearch(db)
        val examples = listOf(
            "제주 렌터카는 공항에서 인수" to "제주 렌터카 어디에서 받아?",
            "아빠 생신은 11월 20일" to "아빠 생신 알려줘",
            "러닝화 사이즈 265" to "러닝화 사이즈가 어떻게 되지?",
            "회의실은 별관 이층" to "회의실 위치",
            "마포구 합정동 필라테스" to "합정동에서 필라테스",
            "도서관 반납일은 목요일" to "도서관 반납일",
            "부산 출장 숙소는 해운대" to "부산에서 출장 숙소",
            "고양이 사료는 연어" to "고양이 사료",
            "판교역 주차장 입구" to "판교역주차장",
            "Northwind meeting room Cedar" to "Which room for Northwind?",
            "Studio piano lesson Tuesday" to "piano lesson",
            "Bicycle frame size medium" to "bicycle frame size",
            "Preferred airport terminal 2" to "airport terminal",
            "Storage locker number 305" to "locker 305",
            "Paper notebooks use dotted pages" to "paper notebooks",
            "Gluten free dessert" to "gluten free",
            "Project Helix review" to "project helix",
            "연차 신청은 사내 포털" to "휴가 어디서 올리지?",
            "commute via subway" to "how do I get to work?",
            "엄마는 국화를 좋아함" to "어머니가 선호하는 꽃"
        )
        val w = db.writable
        w.beginTransaction()
        try {
            for (table in listOf("conversations","messages","memories","app_tips","app_routes")) {
                w.rawQuery("SELECT 1 FROM $table LIMIT 1", null).use { check(!it.moveToFirst()) { "Use an empty emulator" } }
            }
            w.execSQL("INSERT INTO conversations(id,title,updated_at) VALUES(1,'Active',1),(2,'Archive',2),(3,'Noise',3)")
            val m = w.compileStatement("INSERT INTO memories(id,text,kind,confidence,created_at,updated_at,due) VALUES(?,?,'ME',?,1,?,?)")
            val c = w.compileStatement("INSERT INTO messages(id,conversation_id,role,text,steps_json,created_at) VALUES(?,?,?,?,'[]',?)")
            for (id in 1L..10000L) {
                m.bindLong(1,id)
                m.bindString(2,when(id) {
                    1L -> "모임 오로라 자료실"
                    2L -> "서울숲생일선물"
                    3L -> "bluebird reservation"
                    4L -> "해오름 독서회"
                    5L -> "café saison"
                    6L -> "기차표 예매"
                    7L -> "orbit 73"
                    8L -> "drawing art"
                    9L -> "Atlas record"
                    10L -> "해솔 모임 예약"
                    in 11L..30L -> examples[id.toInt()-11].first
                    in 31L..200L -> "neutral$id"
                    in 201L..3000L -> "모임 일정 $id"
                    in 3001L..6000L -> "모임 해솔 $id"
                    in 6001L..8000L -> "Atlas record $id"
                    else -> "cart orbit 731 $id"
                })
                m.bindString(3, if (id in 6001L..8000L) "GUESS" else "SURE")
                m.bindLong(4,id)
                if (id == 6L) m.bindString(5,"12월 25일") else m.bindNull(5)
                m.executeInsert()
                c.bindLong(1,id)
                c.bindLong(2,when { id == 2L -> 2L; id > 9400L -> 3L; else -> 1L })
                // Complete each synthetic topic so startup recovery cannot append an interruption.
                c.bindString(3,if (id%2L == 0L) "ASSISTANT" else "USER")
                c.bindString(4,when (id) {
                    1L -> "nebula ledger correct"
                    2L -> "prism ledger correct"
                    else -> "ledger ordinary message sequence $id"
                })
                c.bindLong(5,id)
                c.executeInsert()
            }
            c.close()
            m.close()
            w.setTransactionSuccessful()
        } finally { w.endTransaction() }
        val out = JSONObject()
        suspend fun time(name: String, count: Int, block: suspend (Int) -> Unit) {
            val times = JSONArray()
            repeat(count) {
                val start = SystemClock.elapsedRealtimeNanos()
                block(it)
                times.put((SystemClock.elapsedRealtimeNanos()-start)/1000)
            }
            out.put(name, times)
        }
        val queries = listOf("오로라 모임","생일 선물","bluebird","해오름독서회","cafe\u0301","12월 25일","orbit 73","art","Atlas record","해솔 모임 예약")
        // "legacy" runs against the archived pre-change APK with the original prompt path.
        suspend fun prompt(q: String) = if (legacy)
            MemoryRanker.top(q, store.candidates(q).filter { MemorySecrets.refusal(it.text) == null })
        else store.promptMatches(q)
        val ranks = JSONArray()
        val chars = JSONArray()
        time("promptUs", 50) { i ->
            val found = prompt(queries[i%10])
            if (i<10) {
                ranks.put(found.indexOfFirst { it.memory.id == i+1L } + 1)
                chars.put(MemoryRanker.block(found).length)
            }
        }
        out.put("ranks",ranks).put("chars",chars)
        val extra = JSONArray()
        examples.forEachIndexed { i, pair ->
            extra.put(prompt(pair.second).indexOfFirst { it.memory.id == 11L + i } + 1)
        }
        out.put("extraRanks", extra)
        val unrelated = listOf("planets", "marble", "artifact", "frost", "몽골 여행", "창문 수리", "어항 청소", "종이컵", "artwork", "셔틀버스")
        out.put("unrelatedHits", unrelated.count { prompt(it).isNotEmpty() })
        var rows = 0
        time("topicUs", 12) { rows = (if (legacy) chats.messages(1) else chats.preview(1)).first().size }
        out.put("topicRows",rows)
        time("historyUs",12) { check(chats.history(1) { null }.isNotEmpty()) }
        time("timelineUs",12) { check(chats.timeline().first().messages.size==40) }
        out.put("archive",search.search("prism ledger",5,1).firstOrNull()?.conversationId)
        if (legacy) {
            out.put("earlier",search.search("nebula ledger",5,1).firstOrNull()?.conversationId)
        } else {
            verifyNewPaths(out, db, chats, search, store)
        }
        return out.toString()
    }

    private suspend fun verifyNewPaths(out: JSONObject, db: ChatDb, chats: SqliteChatRepository,
                                       search: SqliteConversationSearch, store: SqliteMemoryStore) {
        val cutoff = checkNotNull(chats.historyWindow(1) { null }.lastOmittedId)
        val scoped = search.includingEarlier(1, cutoff)
        out.put("earlier", scoped.search("nebula ledger",5,1).firstOrNull()?.conversationId)
        check(scoped.search("nebula",5,2).none { it.conversationId == 2L })
        check(scoped.search("nebula",5,1).single().conversationId == 1L)
        check(search.search("nebula",5,1).isEmpty())
        check(chats.preview(1).first().map { it.id } == (9361L..9400L).toList())
        check(chats.messages(1).first().size == 9399)
        check(chats.interruptedBefore(Long.MAX_VALUE).isEmpty())
        val long = chats.createConversation("Short turns")
        db.writable.execSQL("WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM n WHERE i<1500) " +
            "INSERT INTO messages(conversation_id,role,text,steps_json,created_at) SELECT ?, 'USER', 'x', '[]', i FROM n",
            arrayOf(long))
        check(chats.historyWindow(long) { null }.items.size == 1500)
        check(chats.interruptedBefore(1501) == listOf(long))
        check(chats.interruptedBefore(1500).isEmpty())
        val cardTopic = chats.createConversation("Fold")
        chats.addMessage(cardTopic, MessageRole.ASSISTANT, "old", cards = listOf(com.phoneuse.cards.ResultsCard("result")))
        repeat(45) { chats.addMessage(cardTopic, MessageRole.USER, "next") }
        check(chats.preview(cardTopic).first().first().cards.isNotEmpty())
        val peer = SqliteMemoryStore(db)
        val costs = JSONArray()
        repeat(24) { i ->
            val key = "quartz$i"
            val id = store.add(NewMemory(key, MemoryKind.PERSON, Confidence.GUESS)).id
            check(peer.confirmed(key,10).isEmpty())
            check(peer.confirm(id))
            check(store.confirmed(key,10).single().id == id)
            val start = SystemClock.elapsedRealtimeNanos()
            val revised = "zircon$i"
            check(store.update(id,revised,MemoryKind.HABIT))
            check(peer.promptMatches(revised).single().memory.id == id)
            costs.put((SystemClock.elapsedRealtimeNanos()-start)/1000)
            check(peer.confirmed(key,10).isEmpty())
            check(peer.delete(id))
            check(store.confirmed(revised,10).isEmpty())
        }
        out.put("editAndReadUs", costs)
        val saved = store.add(NewMemory("valid fact", MemoryKind.ME)).id
        peer.add(NewMemory("valid fact", MemoryKind.ME, Confidence.GUESS, due="untrusted"))
        check(store.get(saved)?.due == null)
        val merge = store.add(NewMemory("retired fact", MemoryKind.ME)).id
        check(peer.update(merge,"valid fact",MemoryKind.ME))
        check(store.get(merge)==null && store.confirmed("retired",10).isEmpty())
        check(store.confirmed("valid",10).single().id == saved)
        check(runCatching { peer.add(NewMemory("example",MemoryKind.ME,due="PIN 123456")) }.isFailure)
        chats.delete(1)
        check(scoped.search("nebula",5,1).isEmpty())
        peer.deleteAll()
        check(store.observeOnce().isEmpty() && store.confirmed("모임",10).isEmpty())
        out.put("mutationChecks",true)
    }
}
