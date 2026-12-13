package state

import java.time.Instant

sealed interface LoadedState {
    data object Missing : LoadedState
    data class Corrupt(val reason: String) : LoadedState
    data class Ok(val state: State) : LoadedState
}

interface StateStore {
    fun load(): LoadedState
    fun save(state: State)
    fun recordRunCompleted(at: Instant)
}
