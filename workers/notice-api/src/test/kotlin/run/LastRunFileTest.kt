package run

import java.nio.file.Files
import java.time.Instant
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LastRunFileTest {
    private val dir = Files.createTempDirectory("last-run-test")

    @Test
    fun `실행이 끝난 시각을 healthcheck용 파일에 남긴다`() {
        val now = Instant.parse("2026-12-16T03:00:00Z")
        LastRunFile(dir).recordRunCompleted(now)
        assertEquals(now.epochSecond.toString(), dir.resolve("last-run").readText().trim())
        assertTrue(Files.notExists(dir.resolve("last-run.tmp")))
        assertEquals(now, LastRunFile(dir).read())
    }

    @Test
    fun `파일이 없거나 깨졌으면 null이다`() {
        assertNull(LastRunFile(dir).read())
        Files.writeString(dir.resolve("last-run"), "깨진 값")
        assertNull(LastRunFile(dir).read())
    }
}
