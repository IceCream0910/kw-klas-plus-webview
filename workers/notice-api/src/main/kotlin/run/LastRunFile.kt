package run

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.Instant

fun interface RunRecorder {
    fun recordRunCompleted(at: Instant)
}

class LastRunFile(private val dir: Path) : RunRecorder {
    override fun recordRunCompleted(at: Instant) {
        Files.createDirectories(dir)
        val target = dir.resolve("last-run")
        val temp = dir.resolve("last-run.tmp")
        Files.writeString(temp, "${at.epochSecond}\n")
        Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING)
    }

    fun read(): Instant? = runCatching { Instant.ofEpochSecond(Files.readString(dir.resolve("last-run")).trim().toLong()) }.getOrNull()
}
