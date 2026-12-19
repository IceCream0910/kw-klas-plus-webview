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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

object FcmErrors {
    // 인증·설정 오류(서비스 계정 키, APNs 인증서, 프로젝트 불일치)는 메시지가 아니라 서버 설정 문제라 모든 발송에 걸린다.
    // 영구 오류로 보면 고칠 때까지 쌓인 알림을 모두 지우게 되므로 대기열에 남긴다.
    private val transientCodes = setOf(
        MessagingErrorCode.UNAVAILABLE,
        MessagingErrorCode.INTERNAL,
        MessagingErrorCode.QUOTA_EXCEEDED,
        MessagingErrorCode.SENDER_ID_MISMATCH,
        MessagingErrorCode.THIRD_PARTY_AUTH_ERROR,
    )
    private val transientStatuses = setOf(401, 403, 429)

    fun classify(code: MessagingErrorCode?, httpStatus: Int?): PushResult {
        val reason = listOfNotNull(code?.name, httpStatus?.let { "HTTP $it" }).joinToString(" ").ifEmpty { "알 수 없는 오류" }
        val transient = when {
            code != null -> code in transientCodes
            httpStatus == null -> true
            else -> httpStatus in transientStatuses || httpStatus >= 500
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

    companion object {
        fun create(credentialsPath: Path): FcmPushSender {
            val credentials = Files.newInputStream(credentialsPath).use { GoogleCredentials.fromStream(it) }
            val app = FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(credentials).build())
            return FcmPushSender(FirebaseMessaging.getInstance(app))
        }
    }
}

internal fun PushMessage.toFcm(now: Instant): Message = Message.builder()
    .apply { condition?.let { setCondition(it) } ?: setTopic(topics.single()) }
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
