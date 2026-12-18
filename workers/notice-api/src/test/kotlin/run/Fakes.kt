package run

import alert.Alerter
import alert.DailySummary
import fetch.FetchResult
import fetch.HttpFetcher
import push.PushMessage
import push.PushResult
import push.PushSender
import time.Clock
import java.time.Instant

class FakeHttp(val routes: MutableMap<String, FetchResult> = mutableMapOf()) : HttpFetcher {
    val requested = mutableListOf<String>()

    override suspend fun get(url: String, charset: String): FetchResult {
        requested += url
        return routes[url] ?: FetchResult.Success("<html></html>")
    }
}

class FakePushSender : PushSender {
    val sent = mutableListOf<PushMessage>()
    var resultFor: (PushMessage) -> PushResult = { PushResult.Sent }

    override suspend fun send(message: PushMessage): PushResult = resultFor(message).also { if (it == PushResult.Sent) sent += message }
}

class FakeAlerter : Alerter {
    val warnings = mutableListOf<String>()
    val summaries = mutableListOf<DailySummary>()

    override suspend fun warn(message: String) {
        warnings += message
    }

    override suspend fun dailySummary(summary: DailySummary) {
        summaries += summary
    }
}

class FakeRunRecorder : RunRecorder {
    var lastRun: Instant? = null

    override fun recordRunCompleted(at: Instant) {
        lastRun = at
    }
}

class FakeClock(var now: Instant) : Clock {
    var tick: java.time.Duration = java.time.Duration.ZERO

    override fun now(): Instant = now.also { now = now.plus(tick) }
}
