package config

import board.BoardConfig
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

data class AppConfig(
    val dryRun: Boolean,
    val credentialsPath: Path?,
    val discordWebhookUrl: String?,
    val stateDir: Path,
    val pollInterval: Duration,
    val boardsFile: Path?,
    val quietHours: Boolean,
) {
    fun loadBoards(): BoardConfig = BoardConfig.load(
        boardsFile?.readText()
            ?: requireNotNull(javaClass.getResource("/boards.json")) { "이미지 안에 boards.json이 없습니다" }.readText(),
    )

    override fun toString(): String =
        "AppConfig(dryRun=$dryRun, credentialsPath=$credentialsPath, discordWebhook=${if (discordWebhookUrl != null) "설정됨" else "없음"}, " +
            "stateDir=$stateDir, pollInterval=$pollInterval, boardsFile=$boardsFile, quietHours=$quietHours)"

    companion object {
        val MIN_POLL_INTERVAL = 5.minutes

        fun fromEnv(env: Map<String, String> = System.getenv()): AppConfig {
            fun value(name: String) = env[name]?.trim()?.takeIf { it.isNotEmpty() }
            fun flag(name: String, default: Boolean) = when (val raw = value(name)) {
                null -> default
                "true" -> true
                "false" -> false
                else -> throw IllegalArgumentException("$name 값은 true 또는 false여야 합니다: $raw")
            }

            val dryRun = flag("DRY_RUN", default = true)
            val credentials = value("GOOGLE_APPLICATION_CREDENTIALS")?.let(Path::of)
            require(dryRun || credentials != null) { "DRY_RUN=false이면 GOOGLE_APPLICATION_CREDENTIALS가 필요합니다" }
            val interval = value("POLL_INTERVAL")?.let {
                requireNotNull(Duration.parseOrNull(it)) { "POLL_INTERVAL 형식이 틀렸습니다: $it" }
            } ?: 15.minutes
            require(interval >= MIN_POLL_INTERVAL) { "POLL_INTERVAL은 $MIN_POLL_INTERVAL 이상이어야 합니다: $interval" }

            return AppConfig(
                dryRun = dryRun,
                credentialsPath = credentials,
                discordWebhookUrl = value("DISCORD_WEBHOOK_URL"),
                stateDir = Path.of(value("STATE_DIR") ?: "/data"),
                pollInterval = interval,
                boardsFile = value("BOARDS_FILE")?.let(Path::of),
                quietHours = flag("QUIET_HOURS", default = true),
            )
        }
    }
}
