package push

import time.KST
import java.time.Instant

class QuietHours(private val enabled: Boolean, private val startHour: Int = 0, private val endHour: Int = 8) {
    fun isQuiet(now: Instant): Boolean = enabled && now.atZone(KST).hour in startHour until endHour
}
