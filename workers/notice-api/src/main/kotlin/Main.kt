import alert.DiscordAlerter
import alert.LogAlerter
import config.AppConfig
import fetch.KtorFetcher
import fetch.Pacer
import fetch.createHttpClient
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import push.DryRunPushSender
import push.FcmPushSender
import push.QuietHours
import run.HttpPageSource
import run.NoticeRunner
import state.FileStateStore
import time.Clock

fun main() = runBlocking {
    val config = AppConfig.fromEnv()
    val boards = config.loadBoards()
    println("시작: $config, 게시판 ${boards.boards.size}곳")

    val alerter = config.discordWebhookUrl?.let { DiscordAlerter(createHttpClient(), it) } ?: LogAlerter()
    val sender = if (config.dryRun) DryRunPushSender() else FcmPushSender.create(requireNotNull(config.credentialsPath))
    val pacer = Pacer()
    val runner = NoticeRunner(
        config = boards,
        pages = HttpPageSource(KtorFetcher(createHttpClient()), pacer),
        store = FileStateStore(config.stateDir),
        sender = sender,
        alerter = alerter,
        clock = Clock.System,
        quietHours = QuietHours(enabled = config.quietHours),
        pollInterval = config.pollInterval,
        dryRun = config.dryRun,
    )

    while (true) {
        pacer.beforeRun()
        try {
            runner.runOnce()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            alerter.warn("실행 중 오류: ${e.javaClass.simpleName}")
        }
        delay(config.pollInterval)
    }
}
