import alert.DiscordAlerter
import alert.LogAlerter
import api.ApiContext
import api.noticeApi
import config.AppConfig
import db.Database
import fetch.KtorFetcher
import fetch.Pacer
import fetch.createHttpClient
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import push.DryRunPushSender
import push.FcmPushSender
import push.QuietHours
import run.CollectRunner
import run.HttpPageSource
import run.LastRunFile
import time.Clock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

fun main() = runBlocking {
    val config = AppConfig.fromEnv()
    val boards = config.loadBoards()
    println("시작: $config, 게시판 ${boards.boards.size}곳")

    val alerter = config.discordWebhookUrl?.let { DiscordAlerter(createHttpClient(), it) } ?: LogAlerter()
    val db = try {
        Database.open(config.stateDir.resolve("notice.db"))
    } catch (e: Exception) {
        alerter.warn("DB를 열지 못했습니다: ${e.javaClass.simpleName} ${e.message}")
        throw e
    }
    val lastRun = LastRunFile(config.stateDir)
    val sender = if (config.dryRun) DryRunPushSender() else FcmPushSender.create(requireNotNull(config.credentialsPath))
    val pacer = Pacer()
    val runner = CollectRunner(
        config = boards,
        pages = HttpPageSource(KtorFetcher(createHttpClient()), pacer),
        db = db,
        sender = sender,
        alerter = alerter,
        clock = Clock.System,
        quietHours = QuietHours(enabled = config.quietHours),
        retention = config.retention.toJavaDuration(),
        dryRun = config.dryRun,
        recorder = lastRun,
        beforeBoards = pacer::beforeRun,
    )

    embeddedServer(CIO, port = config.apiPort) {
        noticeApi(ApiContext(boards, db, Clock.System, lastRunAt = lastRun::read, corsOrigins = config.corsOrigins, docs = config.apiDocs))
    }.start(wait = false)

    while (true) {
        try {
            runner.runOnce()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            alerter.warn("실행 중 오류: ${e.javaClass.simpleName}")
        }
        delay(1.minutes)
    }
}
