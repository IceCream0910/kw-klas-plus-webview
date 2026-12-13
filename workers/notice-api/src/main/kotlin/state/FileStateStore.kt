package state

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.Instant
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class FileStateStore(private val dir: Path) : StateStore {
    private val stateFile = dir.resolve("state.json")
    private val json = Json { ignoreUnknownKeys = true }

    override fun load(): LoadedState {
        if (!stateFile.exists()) return LoadedState.Missing
        return try {
            LoadedState.Ok(json.decodeFromString<State>(stateFile.readText()))
        } catch (e: SerializationException) {
            corrupt(e)
        } catch (e: IllegalArgumentException) {
            corrupt(e)
        }
    }

    override fun save(state: State) = writeAtomically(stateFile, json.encodeToString(state))

    override fun recordRunCompleted(at: Instant) = writeAtomically(dir.resolve("last-run"), "${at.epochSecond}\n")

    private fun corrupt(e: Exception): LoadedState {
        Files.move(stateFile, dir.resolve("state.json.corrupt-${Instant.now().epochSecond}"), REPLACE_EXISTING)
        return LoadedState.Corrupt(e.message ?: e.javaClass.simpleName)
    }

    private fun writeAtomically(target: Path, text: String) {
        Files.createDirectories(dir)
        val temp = target.resolveSibling("${target.fileName}.tmp")
        Files.writeString(temp, text)
        Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING)
    }
}
