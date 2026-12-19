package com.dawray.edity.ai

import android.content.Context
import com.dawray.edity.style.StyleProfile
import com.dawray.edity.style.StyleStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Long jobs that keep going when you switch tabs: the brain download and style learning. */
sealed interface JobState {
    data object Idle : JobState
    data class Running(val progress: Float, val line: String) : JobState
    data class Failed(val message: String) : JobState
}

private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

object BrainDownload {
    private val _state = MutableStateFlow<JobState>(JobState.Idle)
    val state: StateFlow<JobState> = _state
    private var job: Job? = null

    fun start(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        _state.value = JobState.Running(0f, "Starting…")
        job = appScope.launch {
            val brain = Brain(app)
            _state.value = try {
                brain.download(
                    onProgress = { p -> _state.value = JobState.Running(p, "${(p * 100).toInt()}%") },
                    cancelled = { !isActive },
                )
                JobState.Idle
            } catch (e: Exception) {
                if (!isActive) JobState.Idle else JobState.Failed(e.message ?: "The download stopped. Tap to carry on.")
            }
        }
    }

    fun pause() {
        job?.cancel()
        _state.value = JobState.Idle
    }
}

object StyleLearning {
    private val _state = MutableStateFlow<JobState>(JobState.Idle)
    val state: StateFlow<JobState> = _state
    /** Bumped whenever a new style is saved, so screens reload it. */
    val version = MutableStateFlow(0)
    private var job: Job? = null

    fun start(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        _state.value = JobState.Running(0f, "Getting ready…")
        job = appScope.launch {
            _state.value = try {
                StyleStore(app).learn { p, line -> _state.value = JobState.Running(p, line) }
                version.value++
                JobState.Idle
            } catch (e: Exception) {
                JobState.Failed(e.message ?: "I couldn't study those videos.")
            }
        }
    }

    fun reset(context: Context) {
        if (job?.isActive == true) return
        StyleStore(context.applicationContext).reset()
        version.value++
    }

    fun current(context: Context): StyleProfile? = StyleStore(context.applicationContext).load()
}
