package db

import board.Notice
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoticeRepositoryTest {
    private val db = tempDatabase()
    private val repo = NoticeRepository()
    private val t0 = Instant.parse("2026-12-16T00:00:00Z")

    private fun notice(
        boardId: String,
        id: String,
        posted: String,
        modified: String? = null,
        title: String = "글 $id",
        pinned: Boolean = false,
        category: String? = null,
        author: String? = null,
        views: Int? = null,
    ) = Notice(
        boardId = boardId,
        id = id,
        title = title,
        url = "https://$boardId.kw.ac.kr/$id",
        postedAt = LocalDate.parse(posted),
        isPinned = pinned,
        category = category,
        author = author,
        modifiedAt = modified?.let(LocalDate::parse),
        views = views,
    )

    private fun save(vararg notices: Notice, at: Instant = t0) = db.transaction { repo.upsert(it, notices.toList(), at) }

    private fun list(query: NoticeQuery) = db.read { repo.query(it, query) }

    private fun ids(page: NoticePage) = page.items.map { "${it.notice.boardId}:${it.notice.id}" }

    @Test
    fun `새 글은 처음 본 시각과 마지막으로 본 시각을 함께 남긴다`() {
        val saved = notice("kw", "1", "2026-12-15", modified = "2026-12-16", category = "학사", author = "교육지원팀")
            .copy(hasAttachment = true, views = 10)
        save(saved)
        val stored = db.read { repo.find(it, "kw", listOf("1", "2")) }
        assertEquals(setOf("1"), stored.keys)
        assertEquals(saved, stored.getValue("1").notice)
        assertEquals(t0, stored.getValue("1").firstSeenAt)
        assertEquals(t0, stored.getValue("1").lastSeenAt)
    }

    @Test
    fun `이미 있는 글은 내용과 마지막으로 본 시각만 바꾼다`() {
        save(notice("kw", "1", "2026-12-15", views = 1))
        val later = t0.plusSeconds(600)
        save(notice("kw", "1", "2026-12-15", modified = "2026-12-16", title = "고친 제목", views = 5), at = later)
        val stored = db.read { repo.find(it, "kw", listOf("1")) }.getValue("1")
        assertEquals("고친 제목", stored.notice.title)
        assertEquals(LocalDate.of(2026, 12, 16), stored.notice.modifiedAt)
        assertEquals(5, stored.notice.views)
        assertEquals(t0, stored.firstSeenAt)
        assertEquals(later, stored.lastSeenAt)
    }

    @Test
    fun `여러 게시판을 합쳐 수정일이 있으면 수정일, 없으면 작성일 순으로 돌려준다`() {
        save(
            notice("kw", "1", "2026-12-01", modified = "2026-12-14"),
            notice("kw", "2", "2026-12-13"),
            notice("ce", "10", "2026-12-15"),
            notice("ce", "11", "2026-12-14"),
            notice("cs", "20", "2026-12-16"),
        )
        val page = list(NoticeQuery(boards = setOf("kw", "ce")))
        assertEquals(listOf("ce:10", "ce:11", "kw:1", "kw:2"), ids(page))
        assertNull(page.next)
    }

    @Test
    fun `커서로 이어서 읽으면 빠지거나 겹치는 글이 없다`() {
        val all = (1..25).map { notice("ce", "$it", "2026-12-%02d".format(it % 5 + 1)) }
        save(*all.toTypedArray())
        val seen = mutableListOf<String>()
        var cursor: Cursor? = null
        do {
            val page = list(NoticeQuery(boards = setOf("ce"), limit = 7, cursor = cursor))
            seen += ids(page)
            cursor = page.next
        } while (cursor != null)
        assertEquals(25, seen.size)
        assertEquals(all.map { "ce:${it.id}" }.toSet(), seen.toSet())
        assertEquals(seen, list(NoticeQuery(boards = setOf("ce"), limit = 100)).let(::ids))
    }

    @Test
    fun `커서는 문자열로 바꿨다가 되돌릴 수 있고 깨진 값은 null이다`() {
        val cursor = Cursor(pinned = 1, sortDate = "2026-12-16", postedAt = "2026-12-01", boardId = "kw", noticeId = "53844")
        assertEquals(cursor, Cursor.decode(cursor.encode()))
        assertNull(Cursor.decode("깨진 커서"))
    }

    @Test
    fun `카테고리로 거른다`() {
        save(
            notice("kw", "1", "2026-12-15", category = "학사"),
            notice("kw", "2", "2026-12-15", category = "일반"),
            notice("kw", "3", "2026-12-14", category = "학사"),
        )
        assertEquals(listOf("kw:1", "kw:3"), ids(list(NoticeQuery(boards = setOf("kw"), categories = setOf("학사")))))
    }

    @Test
    fun `고정 공지를 먼저 보여 줄 수 있다`() {
        save(
            notice("ce", "1", "2026-12-15"),
            notice("ce", "2", "2026-12-01", pinned = true),
            notice("ce", "3", "2026-12-14"),
        )
        assertEquals(listOf("ce:1", "ce:3", "ce:2"), ids(list(NoticeQuery(boards = setOf("ce")))))
        val first = list(NoticeQuery(boards = setOf("ce"), pinnedFirst = true, limit = 1))
        assertEquals(listOf("ce:2"), ids(first))
        assertEquals(listOf("ce:1", "ce:3"), ids(list(NoticeQuery(boards = setOf("ce"), pinnedFirst = true, cursor = first.next))))
    }

    @Test
    fun `제목이나 작성 부서에 검색어가 들어간 글을 찾는다`() {
        save(
            notice("kw", "1", "2026-12-15", title = "장학금 신청 안내", author = "학생복지팀"),
            notice("kw", "2", "2026-12-14", title = "수강신청 일정", author = "교육지원팀"),
            notice("ce", "3", "2026-12-13", title = "학과 장학 안내"),
        )
        assertEquals(listOf("kw:1", "ce:3"), ids(list(NoticeQuery(boards = setOf("kw", "ce"), text = "장학"))))
        assertEquals(listOf("kw:2"), ids(list(NoticeQuery(boards = setOf("kw", "ce"), text = "교육지원"))))
        assertEquals(listOf("kw:1"), ids(list(NoticeQuery(boards = setOf("kw"), text = "장학"))))
    }

    @Test
    fun `검색어의 퍼센트와 밑줄은 글자 그대로 찾는다`() {
        save(
            notice("kw", "1", "2026-12-15", title = "등록금 50% 감면"),
            notice("kw", "2", "2026-12-14", title = "등록금 500원"),
            notice("kw", "3", "2026-12-13", title = "a_b 안내"),
            notice("kw", "4", "2026-12-12", title = "axb 안내"),
        )
        assertEquals(listOf("kw:1"), ids(list(NoticeQuery(boards = setOf("kw"), text = "50%"))))
        assertEquals(listOf("kw:3"), ids(list(NoticeQuery(boards = setOf("kw"), text = "a_b"))))
    }

    @Test
    fun `마지막으로 본 시각과 작성일이 모두 보관 기간보다 오래된 글만 지운다`() {
        val old = t0.minusSeconds(400L * 24 * 3600)
        save(notice("kw", "old", "2025-01-01"), notice("kw", "seenOld", "2025-01-01"), at = old)
        save(notice("kw", "seenOld", "2025-01-01"), notice("kw", "recent", "2026-12-01"))
        save(notice("kw", "postedRecently", "2026-12-10"), at = old)
        val removed = db.transaction {
            repo.purge(it, seenBefore = t0.minusSeconds(365L * 24 * 3600), postedBefore = LocalDate.of(2025, 12, 16))
        }
        assertEquals(1, removed)
        assertEquals(setOf("seenOld", "recent", "postedRecently"), db.read { repo.ids(it, setOf("kw")) })
    }

    @Test
    fun `이번에 고정으로 보이지 않은 그 게시판 글의 고정 표시를 내린다`() {
        save(
            notice("kw", "1", "2026-12-01", pinned = true),
            notice("kw", "2", "2026-12-02", pinned = true),
            notice("kw", "3", "2026-12-03"),
            notice("ce", "9", "2026-12-04", pinned = true),
        )
        db.transaction { repo.unpinExcept(it, "kw", setOf("2")) }
        val kw = db.read { repo.find(it, "kw", listOf("1", "2", "3")) }.mapValues { it.value.notice.isPinned }
        assertEquals(mapOf("1" to false, "2" to true, "3" to false), kw)
        assertEquals(true, db.read { repo.find(it, "ce", listOf("9")) }.getValue("9").notice.isPinned)
    }

    @Test
    fun `게시판별 글 ID 집합을 돌려준다`() {
        save(notice("ce", "1", "2026-12-15"), notice("cs", "2", "2026-12-15"), notice("ic", "3", "2026-12-15"))
        assertEquals(setOf("1", "2"), db.read { repo.ids(it, setOf("ce", "cs")) })
        assertEquals(true, db.read { repo.hasAny(it, "ce") })
        assertEquals(false, db.read { repo.hasAny(it, "cni") })
    }

    @Test
    fun `처음 본 시각이 주어진 시각 이하인 글 ID만 돌려줄 수 있다`() {
        db.transaction { repo.upsert(it, listOf(notice("ce", "old", "2026-12-15")), t0) }
        db.transaction {
            repo.upsert(it, listOf(notice("ce", "new", "2026-12-16"), notice("ce", "old", "2026-12-15")), t0.plusSeconds(3600))
        }
        assertEquals(setOf("old"), db.read { repo.ids(it, setOf("ce"), firstSeenAtMost = t0) })
        assertEquals(setOf("old", "new"), db.read { repo.ids(it, setOf("ce"), firstSeenAtMost = t0.plusSeconds(3600)) })
        assertEquals(setOf("old", "new"), db.read { repo.ids(it, setOf("ce")) })
    }
}
