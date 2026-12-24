package com.kianquiz.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kianquiz.app.AppContainer
import com.kianquiz.app.data.local.ProfileEntity
import com.kianquiz.app.data.local.ProfileSettingsEntity
import com.kianquiz.app.data.repository.ActiveProfile
import com.kianquiz.app.domain.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(private val container: AppContainer) : ViewModel() {

    private val profileRepo = container.profileRepository

    val profiles: StateFlow<List<ProfileEntity>> = profileRepo.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeProfile: StateFlow<ActiveProfile?> = profileRepo.activeProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { profileRepo.ensureDefaultProfile() }
    }

    fun switchTo(id: String) = viewModelScope.launch { profileRepo.switchProfile(id) }
    fun create(name: String) = viewModelScope.launch { profileRepo.createProfile(name) }
    fun rename(id: String, name: String) = viewModelScope.launch { profileRepo.renameProfile(id, name) }
    fun renameBank(id: String, title: String) = viewModelScope.launch { profileRepo.renameBank(id, title) }
    fun delete(id: String) = viewModelScope.launch { profileRepo.deleteProfile(id) }

    fun updateSettings(settings: ProfileSettingsEntity) = viewModelScope.launch { profileRepo.updateSettings(settings) }

    fun toggleTheme() {
        val current = activeProfile.value?.settings ?: return
        val next = if (current.theme == ThemeMode.DARK.name) ThemeMode.LIGHT.name else ThemeMode.DARK.name
        viewModelScope.launch { profileRepo.updateSettings(current.copy(theme = next)) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppViewModel(container) }
        }
    }
}
