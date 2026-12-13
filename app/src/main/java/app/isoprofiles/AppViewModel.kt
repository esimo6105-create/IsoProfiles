package app.isoprofiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.isoprofiles.browser.SessionState
import app.isoprofiles.data.AuditEntity
import app.isoprofiles.model.Profile
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(private val c: AppContainer) : ViewModel() {
    val profiles: StateFlow<List<Profile>> = c.profiles.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val session: StateFlow<SessionState> = c.sessions.state
    val isolation = c.detector.detect()
    val settings = c.settings

    init {
        viewModelScope.launch { c.audit.prune(90) }
    }

    fun start(id: String) { viewModelScope.launch { c.sessions.start(id) } }
    fun stop() { viewModelScope.launch { c.sessions.stop(false) } }
    fun dismissError() = c.sessions.dismissError()

    suspend fun load(id: String?): Profile =
        (id?.let { c.profiles.get(it) }) ?: c.profiles.newDraft()

    fun save(p: Profile, onDone: (List<String>) -> Unit) {
        viewModelScope.launch {
            val errors = c.profiles.validate(p)
            if (errors.isEmpty()) c.profiles.save(p)
            onDone(errors)
        }
    }

    fun duplicate(id: String) { viewModelScope.launch { c.profiles.duplicate(id) } }
    fun delete(id: String) { viewModelScope.launch { c.profiles.delete(id) } }

    fun testProxy(p: Profile, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(c.probe.probe(p.proxy).ok) }
    }

    suspend fun auditTail(): List<AuditEntity> = c.audit.latest(40)
}
