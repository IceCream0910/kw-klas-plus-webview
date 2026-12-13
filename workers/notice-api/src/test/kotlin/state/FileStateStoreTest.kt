package state

import board.Notice
import detect.SeenIds
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FileStateStoreTest {
    private val dir: Path = createTempDirectory("state")
    private val store = FileStateStore(dir)
    private val now = Instant.parse("2026-12-13T03:00:00Z")

    private val state = State(
        boards = mapOf("ce" to BoardState(seen = SeenIds().touch(listOf("3596"), now), consecutiveFailures = 2, retryAfterEpochSeconds = 123)),
        outbox = listOf(Notice("ce", "3616", "제목", "https://ce.kw.ac.kr/1", LocalDate.of(2026, 12, 13), isPinned = true)),
        stats = DailyStats(boards = mapOf("ce" to BoardStats(successes = 3, failures = 1)), sent = 2),
        lastSummaryDate = "2026-12-13",
    )

    @Test
    fun `파일이 없으면 Missing이다`() {
        assertIs<LoadedState.Missing>(store.load())
    }

    @Test
    fun `저장한 상태를 그대로 읽는다`() {
        store.save(state)
        assertEquals(state, (store.load() as LoadedState.Ok).state)
    }

    @Test
    fun `임시 파일에 쓴 뒤 바꿔 넣어 임시 파일이 남지 않는다`() {
        store.save(state)
        store.save(state.copy(lastSummaryDate = "2026-12-14"))
        assertEquals(listOf("state.json"), dir.listDirectoryEntries().map { it.name })
        assertEquals("2026-12-14", (store.load() as LoadedState.Ok).state.lastSummaryDate)
    }

    @Test
    fun `깨진 파일은 옆으로 옮기고 Corrupt를 돌려준다`() {
        dir.resolve("state.json").writeText("{not json")
        assertIs<LoadedState.Corrupt>(store.load())
        assertTrue(!dir.resolve("state.json").exists())
        assertTrue(dir.listDirectoryEntries().any { it.name.startsWith("state.json.corrupt-") })
        assertIs<LoadedState.Missing>(store.load())
    }

    @Test
    fun `실행이 끝난 시각을 healthcheck용 파일에 남긴다`() {
        store.recordRunCompleted(now)
        assertEquals(now.epochSecond.toString(), dir.resolve("last-run").readText().trim())
        assertTrue(Files.notExists(dir.resolve("last-run.tmp")))
    }
}
