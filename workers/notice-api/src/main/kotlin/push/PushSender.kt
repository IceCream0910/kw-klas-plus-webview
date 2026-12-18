package push

sealed interface PushResult {
    data object Sent : PushResult
    data class Transient(val reason: String) : PushResult
    data class Permanent(val reason: String) : PushResult
}

interface PushSender {
    suspend fun send(message: PushMessage): PushResult
}

class DryRunPushSender(private val log: (String) -> Unit = ::println) : PushSender {
    override suspend fun send(message: PushMessage): PushResult {
        log("[DRY_RUN] ${message.target} | ${message.title} | ${message.body} | ${message.data["url"]}")
        return PushResult.Sent
    }
}
