package com.phoneuse.bench

import android.app.Instrumentation
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import com.phoneuse.chat.ChatDb
import com.phoneuse.memory.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/** Seed and measure in separate processes. No query labels or paraphrases are stored in the DB. */
class SemanticBench : Instrumentation() {
    private var mode = ""
    override fun onCreate(arguments: Bundle?) {
        mode = arguments?.getString("mode").orEmpty()
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val report = runCatching {
            check(Build.HARDWARE.startsWith("ranchu"))
            runBlocking {
                when (mode) {
                    "seed" -> seed()
                    "holdout", "checks" -> holdout()
                    else -> measure()
                }
            }
        }.getOrElse { it.stackTraceToString().take(900) }
        finish(0, Bundle().apply { putString("report", report) })
    }

    private val pairs = listOf(
        "아버지 생일은 삼월" to "아빠 생신 언제야",
        "강아지 산책은 저녁" to "반려견 운동 시간",
        "자동차 수리는 영등포" to "차량 정비 어디서",
        "기차 여행은 가을" to "열차 타고 떠나는 시기",
        "아이들 병원은 중앙의원" to "어린이 진료 장소",
        "할머니 댁은 수원" to "조모 거주지",
        "영화 관람은 토요일" to "극장 가는 날",
        "비행기 표는 지훈 담당" to "항공권 구매 책임자",
        "결혼 기념일은 봄" to "웨딩 날짜",
        "회사 점심은 구내식당" to "직장 중식 장소",
        "운동화 크기는 270" to "신발 사이즈 얼마",
        "이사 준비는 상자 열 개" to "집 옮길 때 필요한 박스",
        "dentist appointment Friday" to "dental visit day",
        "bicycle stored downstairs" to "where is my bike kept",
        "physician at Green clinic" to "doctor location",
        "purchase groceries Sunday" to "food shopping day",
        "vacation in Lisbon" to "holiday destination",
        "favourite movie is Arrival" to "which film do I like",
        "salary paid monthly" to "wages frequency",
        "luggage in attic" to "where are the suitcases",
        "cellphone charger in drawer" to "mobile power adapter location",
        "wedding venue by lake" to "marriage ceremony site",
        "attorney contact Morgan" to "lawyer name",
        "children sleep at nine" to "kids bedtime",
        "아침 식사는 오트밀" to "breakfast menu",
        "고양이 이름은 나비" to "cat name",
        "비밀번호 관리자는 별도 앱" to "password manager",
        "도서관 가는 날은 수요일" to "library day",
        "umbrella by the door" to "우산 위치",
        "swimming pool opens Tuesday" to "수영장 개장일",
        "piano class Monday" to "피아노 수업 요일",
        "coffee order is espresso" to "커피 취향",
    )
    private val negatives = listOf("telescope", "copper pipes", "화산 관측", "비누", "satellite orbit",
        "pencil sketch", "세탁기 고장", "server outage", "농구 경기", "낚싯대", "mushroom soup",
        "선인장", "ski resort", "recycling bins", "박물관 입장료", "glacier", "xylophone",
        "telephone bill", "cathedral", "고속도로 통행료", "10083", "pin", "zxqv", "화물 운송")
    private val exact = listOf("별관 82호" to "별관 82", "북극성 회의" to "북극성 회의",
        "Atlas garden" to "atlas garden", "마포구청주차장" to "마포구청 주차장",
        "Café Indigo" to "Cafe\u0301 Indigo", "river 73" to "river 73",
        "산책 시간표" to "산책 시간표", "결혼 준비 목록" to "결혼 준비 목록")

    private fun seed(): String {
        val w = ChatDb.get(targetContext).writable
        w.beginTransaction()
        try {
            for (table in listOf("conversations","messages","memories","app_tips","app_routes")) {
                w.rawQuery("SELECT 1 FROM $table LIMIT 1", null).use { check(!it.moveToFirst()) }
            }
            val facts = (pairs + exact).map { it.first } + listOf("river 731", "별관 821호", "예비 차량 보험",
                "phone case is navy", "영어 수업 교실", "택배 박스는 복도", "class schedule changed")
            w.compileStatement("INSERT INTO memories(id,text,kind,confidence,created_at,updated_at) VALUES(?,?,'ME',?,1,?)").use { m ->
                for (i in 1..10000) {
                    m.bindLong(1,i.toLong())
                    m.bindString(2,facts.getOrNull(i-1) ?: when (i%4) {
                        0 -> "회의 자료 $i"
                        1 -> "garden journal $i"
                        2 -> "일정 북극성 $i"
                        else -> "record $i"
                    })
                    m.bindString(3,if(i%5 == 0 && i>100) "GUESS" else "SURE")
                    m.bindLong(4,i.toLong())
                    m.executeInsert()
                }
            }
            w.setTransactionSuccessful()
        } finally { w.endTransaction() }
        return "seeded"
    }

    // Run last. The first 16 positive and 12 negative cases informed the final translation
    // penalty. The remaining cases were written after freezing the ranking rules.
    private suspend fun holdout(): String {
        val store = SqliteMemoryStore(targetContext)
        check(store.get(10000L) != null)
        val unseen = listOf(
            "부친 고향은 전주" to "아버지 출생지",
            "친구의 혼인 날짜는 사월" to "지인 결혼식 언제",
            "여권은 금고에 보관" to "해외 나갈 때 신분증 어디 뒀지",
            "실내 자전거는 베란다" to "사이클 위치",
            "반려묘 간식은 참치" to "고양이가 좋아하는 먹을거리",
            "지하철 첫차는 다섯 시" to "전철 운행 시작",
            "택시 요금은 경비 처리" to "cab fare",
            "주말 등산은 북한산" to "weekend hiking",
            "grandfather lives in Dublin" to "grandpa address",
            "fridge warranty expires in June" to "refrigerator coverage",
            "sofa fabric is linen" to "couch material",
            "airplane departs at noon" to "flight departure",
            "garbage collection on Thursdays" to "trash pickup",
            "autumn trip is Kyoto" to "fall journey",
            "post office closes early" to "우체국 영업시간",
            "pharmacy near campus" to "약국 위치",
            "모친은 장미를 좋아함" to "어머니 선호 꽃",
            "가족 사진은 서랍에 보관" to "식구들 포토 어디 뒀지",
            "휴대폰 교체는 내년" to "스마트폰 바꾸는 시기",
            "신혼여행 목적지는 스페인" to "허니문 어디로 떠나",
            "자동차 주유는 금요일" to "차량 기름 넣는 요일",
            "직장 상사는 오 과장" to "회사 윗사람 성함",
            "고속버스 승차장은 남문" to "시외 교통편 타는 곳",
            "저녁 식단은 채식" to "석식 메뉴",
            "spectacles frame is green" to "eyeglasses colour",
            "canine treats in pantry" to "dog snacks storage",
            "parcel tracking via Hermes" to "package delivery company",
            "jogging every morning" to "when do I run",
            "rental apartment in Lyon" to "leased flat location",
            "annual checkup in May" to "yearly medical exam",
            "seat near window" to "preferred place on board",
            "air conditioner service in July" to "cooling unit maintenance",
            "세탁소는 골목 끝" to "laundry location",
            "생수는 두 병씩" to "bottled water quantity",
            "museum closed Mondays" to "박물관 휴관일",
            "beach picnic Saturday" to "해변 소풍 일정",
        )
        val absent = listOf("카메라 렌즈","은행 금리","여행자 보험금","스마트워치 충전기","자물쇠 수리","제빵 수업료",
            "weather forecast","concert tickets","hotel cancellation","electricity invoice","train delay","airport lounge",
            "소방서 전화번호","천문대 입장권","연극 좌석","렌즈 세척액","스키 장갑","자격증 시험",
            "solar panels","wireless headphones","shoe polish","fish tank","gardeners club","toll road")
        val expected = unseen.map { store.add(NewMemory(it.first, MemoryKind.PLACE)).id }
        val questions = unseen.map { it.second } + absent
        val prompt = questions.map { q -> store.promptMatches(q).map { it.memory.id } }
        val recall = questions.map { q -> store.confirmed(q, 10).map { it.id } }
        val report = JSONObject().put("expected",JSONArray(expected)).put("prompt",JSONArray(prompt))
            .put("recall",JSONArray(recall))
        check(store.observeOnce().size == 10000 + unseen.size)
        check(questions.map { q -> store.promptMatches(q).map { it.memory.id } } == prompt)
        if (mode == "checks") {
            val peer = SqliteMemoryStore(targetContext)
            val fact = "컴퓨터 보관함은 지하"
            val id = store.add(NewMemory(fact, MemoryKind.TODO, Confidence.GUESS)).id
            check(peer.confirmed("computer", 10).none { it.id == id })
            check(peer.reminderMemories().none { it.id == id })
            check(peer.confirm(id))
            check(store.reminderMemories().any { it.id == id })
            check(store.search("computer", 10, MemoryKind.TODO).single().id == id)
            check(store.search("computer", 10, MemoryKind.PLACE).none { it.id == id })
            check(peer.promptMatches("computer").first().memory.id == id)
            check(store.update(id, "수첩 보관함", MemoryKind.PERSON))
            check(peer.promptMatches("computer").none { it.memory.id == id })
            check(peer.delete(id))
            check(store.reminderMemories().none { it.id == id })
            report.put("checks",true)
        }
        return report.toString()
    }

    private suspend fun measure(): String {
        val questions = (pairs + exact).map { it.second } + negatives
        val first = mode.toInt()
        val start = SystemClock.elapsedRealtimeNanos()
        val store = SqliteMemoryStore(targetContext)
        val cold = store.promptMatches(questions[first])
        val end = SystemClock.elapsedRealtimeNanos()
        val out = JSONObject().put("coldUs", (end-start)/1000)
            .put("processUs", end/1000 - android.os.Process.getStartElapsedRealtime()*1000)
            .put("first",first).put("coldIds",JSONArray(cold.map { it.memory.id }))
        val times = JSONArray()
        val ids = JSONArray()
        var chars = 0
        repeat(4) { pass ->
            for ((i,q) in questions.withIndex()) {
                val before = SystemClock.elapsedRealtimeNanos()
                val result = store.promptMatches(q)
                val elapsed = (SystemClock.elapsedRealtimeNanos()-before)/1000
                if (pass == 0) {
                    ids.put(JSONArray(result.map { it.memory.id }))
                    chars += MemoryRanker.block(result).length
                } else times.put(elapsed)
                if (i == first) check(result==cold)
                check(result.size <= 12 && MemoryRanker.block(result).length <= 2000)
                check(result.all { it.memory.confidence == Confidence.SURE })
            }
        }
        check(store.observeOnce().size == 10000)
        return out.put("ids",ids).put("chars",chars).put("warmUs",times).toString()
    }
}
