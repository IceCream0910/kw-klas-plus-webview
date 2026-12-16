package config

import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppConfigTest {
    @Test
    fun `환경변수가 없으면 기본값을 쓴다`() {
        val config = AppConfig.fromEnv(emptyMap())
        assertTrue(config.dryRun)
        assertNull(config.credentialsPath)
        assertNull(config.discordWebhookUrl)
        assertEquals(Path.of("/data"), config.stateDir)
        assertNull(config.boardsFile)
        assertFalse(config.quietHours)
        assertEquals(365.days, config.retention)
        assertEquals(8080, config.apiPort)
        assertEquals(emptyList<String>(), config.corsOrigins)
        assertFalse(config.apiDocs)
    }

    @Test
    fun `환경변수로 값을 바꾼다`() {
        val config = AppConfig.fromEnv(
            mapOf(
                "DRY_RUN" to "false",
                "GOOGLE_APPLICATION_CREDENTIALS" to "/secrets/fcm.json",
                "DISCORD_WEBHOOK_URL" to "https://discord.com/api/webhooks/1/secret",
                "STATE_DIR" to "/tmp/state",
                "BOARDS_FILE" to "/config/boards.json",
                "QUIET_HOURS" to "true",
                "RETENTION" to "180d",
                "API_PORT" to "9000",
                "CORS_ORIGINS" to "https://klasplus.example, http://localhost:3000",
                "API_DOCS" to "true",
            ),
        )
        assertFalse(config.dryRun)
        assertEquals(Path.of("/secrets/fcm.json"), config.credentialsPath)
        assertEquals(Path.of("/tmp/state"), config.stateDir)
        assertEquals(Path.of("/config/boards.json"), config.boardsFile)
        assertTrue(config.quietHours)
        assertEquals(180.days, config.retention)
        assertEquals(9000, config.apiPort)
        assertEquals(listOf("https://klasplus.example", "http://localhost:3000"), config.corsOrigins)
        assertTrue(config.apiDocs)
    }

    @Test
    fun `보관 기간, 포트, CORS origin 형식이 틀리면 거부한다`() {
        listOf(
            "RETENTION" to "1년",
            "RETENTION" to "12h",
            "API_PORT" to "http",
            "API_PORT" to "70000",
            "CORS_ORIGINS" to "klasplus.example",
            "CORS_ORIGINS" to "https://klasplus.example/path",
        ).forEach { (name, value) ->
            assertFailsWith<IllegalArgumentException>("$name=$value") { AppConfig.fromEnv(mapOf(name to value)) }
        }
    }

    @Test
    fun `실제 발송에는 서비스 계정 키가 필요하다`() {
        assertFailsWith<IllegalArgumentException> { AppConfig.fromEnv(mapOf("DRY_RUN" to "false")) }
    }

    @Test
    fun `참거짓 값이 아니면 거부한다`() {
        assertFailsWith<IllegalArgumentException> { AppConfig.fromEnv(mapOf("DRY_RUN" to "flase")) }
        assertFailsWith<IllegalArgumentException> { AppConfig.fromEnv(mapOf("QUIET_HOURS" to "1")) }
        assertFailsWith<IllegalArgumentException> { AppConfig.fromEnv(mapOf("API_DOCS" to "yes")) }
    }

    @Test
    fun `게시판별 주기로 바뀐 POLL_INTERVAL이 남아 있으면 시작하지 않는다`() {
        val error = assertFailsWith<IllegalArgumentException> { AppConfig.fromEnv(mapOf("POLL_INTERVAL" to "15m")) }
        assertTrue("boards.json" in error.message!!, error.message)
    }

    @Test
    fun `문자열로 바꿀 때 webhook 주소를 드러내지 않는다`() {
        val config = AppConfig.fromEnv(mapOf("DISCORD_WEBHOOK_URL" to "https://discord.com/api/webhooks/1/secret"))
        assertFalse("secret" in config.toString(), config.toString())
    }

    @Test
    fun `기본 게시판 설정은 이미지 안의 boards_json이다`() {
        assertEquals(28, AppConfig.fromEnv(emptyMap()).loadBoards().boards.size)
    }

    @Test
    fun `BOARDS_FILE로 게시판 설정을 덮어쓴다`() {
        val file = createTempDirectory("boards").resolve("boards.json")
        file.writeText(
            """{"boards": [{"boardId": "ce", "name": "컴퓨터정보공학부", "kind": "department", "type": "type-b",
                "url": "https://ce.kw.ac.kr/department_office/lecture.php", "topic": "notice-ce", "siteType": "2"}]}""",
        )
        val boards = AppConfig.fromEnv(mapOf("BOARDS_FILE" to file.toString())).loadBoards()
        assertEquals(listOf("ce"), boards.boards.map { it.boardId })
    }
}
