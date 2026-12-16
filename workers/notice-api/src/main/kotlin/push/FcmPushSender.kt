package push

import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.AndroidConfig
import com.google.firebase.messaging.AndroidNotification
import com.google.firebase.messaging.ApnsConfig
import com.google.firebase.messaging.Aps
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingException
import com.google.firebase.messaging.Message
import com.google.firebase.messaging.MessagingErrorCode
import com.google.firebase.messaging.Notification
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FcmErrors {
    private val transientCodes = setOf(MessagingErrorCode.UNAVAILABLE, MessagingErrorCode.INTERNAL, MessagingErrorCode.QUOTA_EXCEEDED)

    fun classify(code: MessagingErrorCode?, httpStatus: Int?): PushResult {
        val reason = listOfNotNull(code?.name, httpStatus?.let { "HTTP $it" }).joinToString(" ").ifEmpty { "알 수 없는 오류" }
        val transient = when {
            code != null -> code in transientCodes
            httpStatus == null -> true
            else -> httpStatus == 429 || httpStatus >= 500
        }
        return if (transient) PushResult.Transient(reason) else PushResult.Permanent(reason)
    }
}

class FcmPushSender(private val messaging: FirebaseMessaging) : PushSender {
    override suspend fun send(message: PushMessage): PushResult = withContext(Dispatchers.IO) {
        try {
            messaging.send(message.toFcm(Instant.now()))
            PushResult.Sent
        } catch (e: FirebaseMessagingException) {
            FcmErrors.classify(e.messagingErrorCode, e.httpResponse?.statusCode)
        }
    }

    private fun PushMessage.toFcm(now: Instant): Message =
        Message.builder()
            .setTopic(topic)
            .setNotification(Notification.builder().setTitle(title).setBody(body).build())
            .putAllData(data)
            .setAndroidConfig(
                AndroidConfig.builder()
                    .setTtl(ttl.toMillis())
                    .setNotification(AndroidNotification.builder().setChannelId(androidChannelId).setTag(collapseKey).build())
                    .build(),
            )
            .setApnsConfig(
                ApnsConfig.builder()
                    .putHeader("apns-expiration", now.plus(ttl).epochSecond.toString())
                    .apply { collapseKey?.let { putHeader("apns-collapse-id", it) } }
                    .setAps(Aps.builder().setThreadId(threadId).build())
                    .build(),
            )
            .build()

    companion object {
        fun create(credentialsPath: Path): FcmPushSender {
            val credentials = Files.newInputStream(credentialsPath).use { GoogleCredentials.fromStream(it) }
            val app = FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(credentials).build())
            return FcmPushSender(FirebaseMessaging.getInstance(app))
        }
    }
}
