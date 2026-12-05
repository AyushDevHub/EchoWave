package com.howdy.echowave.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.howdy.echowave.BuildConfig
import com.howdy.echowave.data.remote.update.LatestAppRelease
import com.howdy.echowave.data.remote.update.ReleaseNotes
import com.howdy.echowave.data.remote.update.ReleaseUpdateRepository
import com.howdy.echowave.data.remote.update.UpdateCheckResult
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface UpdateStatus {
    data object Checking : UpdateStatus
    data object Current : UpdateStatus
    data object Failed : UpdateStatus
    data class Available(val release: LatestAppRelease) : UpdateStatus
}

class UpdateViewModel(private val repository: ReleaseUpdateRepository) : ViewModel() {
    val whatsNew: StateFlow<ReleaseNotes?> = repository.whatsNew
    val status: StateFlow<UpdateCheckResult> = repository.updateResult

    fun check(force: Boolean = false) {
        viewModelScope.launch { repository.checkForUpdate(BuildConfig.VERSION_NAME, force) }
    }

    fun showWhatsNew() {
        viewModelScope.launch { repository.showWhatsNew(BuildConfig.VERSION_NAME) }
    }

    fun dismissWhatsNew(version: String) = repository.dismissWhatsNew(version)

    class Factory(private val repository: ReleaseUpdateRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = UpdateViewModel(repository) as T
    }
}
