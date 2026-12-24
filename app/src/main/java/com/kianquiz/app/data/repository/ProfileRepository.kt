package com.kianquiz.app.data.repository

import com.kianquiz.app.data.local.AppStateEntity
import androidx.room.withTransaction
import com.kianquiz.app.data.local.KianQuizDatabase
import com.kianquiz.app.data.local.ProfileDao
import com.kianquiz.app.data.local.ProfileEntity
import com.kianquiz.app.data.local.ProfileSettingsEntity
import com.kianquiz.app.domain.DEFAULT_PAGE_SIZE
import com.kianquiz.app.domain.DEFAULT_PASS_COUNT
import com.kianquiz.app.domain.GENERAL_TOPIC
import com.kianquiz.app.domain.SortMode
import com.kianquiz.app.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.UUID

data class ActiveProfile(
    val profile: ProfileEntity,
    val settings: ProfileSettingsEntity
)

class ProfileRepository(private val db: KianQuizDatabase) {
    private val dao: ProfileDao get() = db.profileDao()

    val profiles: Flow<List<ProfileEntity>> = dao.observeAll()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeProfile: Flow<ActiveProfile?> =
        dao.observeAppState().flatMapLatest { state ->
            val id = state?.activeProfileId
            if (id == null) flowOf(null)
            else combine(dao.observeAll(), dao.observeSettings(id)) { list, settings ->
                val profile = list.firstOrNull { it.id == id } ?: return@combine null
                ActiveProfile(profile, settings ?: defaultSettings(id))
            }
        }.distinctUntilChanged()

    fun observeSettings(profileId: String): Flow<ProfileSettingsEntity?> = dao.observeSettings(profileId)

    suspend fun ensureDefaultProfile(): String {
        val state = dao.getAppState()
        val existing = dao.getById(state?.activeProfileId ?: "")
        if (existing != null) return existing.id
        val all = dao.getAll()
        if (all.isNotEmpty()) {
            val id = all.first().id
            dao.setAppState(AppStateEntity(1, id))
            return id
        }
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        dao.insert(ProfileEntity(id, "پروفایل اصلی", "بانک سوال", now, now))
        dao.setSettings(defaultSettings(id))
        dao.setAppState(AppStateEntity(1, id))
        return id
    }

    fun defaultSettings(profileId: String): ProfileSettingsEntity = ProfileSettingsEntity(
        profileId = profileId,
        passCount = DEFAULT_PASS_COUNT,
        activePass = 1,
        pageSize = DEFAULT_PAGE_SIZE,
        sortMode = SortMode.ORIGINAL.name,
        theme = ThemeMode.SYSTEM.name,
        defaultTopic = GENERAL_TOPIC,
        autoNumberIds = true
    )

    suspend fun createProfile(name: String): String {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        dao.insert(ProfileEntity(id, name.trim().ifEmpty { "پروفایل جدید" }, "بانک سوال", now, now))
        dao.setSettings(defaultSettings(id))
        dao.setAppState(AppStateEntity(1, id))
        return id
    }

    suspend fun renameProfile(id: String, newName: String) {
        val p = dao.getById(id) ?: return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        dao.update(p.copy(name = clean, updatedAt = System.currentTimeMillis()))
    }

    suspend fun renameBank(id: String, title: String) {
        val p = dao.getById(id) ?: return
        dao.update(p.copy(bankTitle = title.trim().ifEmpty { "بانک سوال" }, updatedAt = System.currentTimeMillis()))
    }

    suspend fun switchProfile(id: String) {
        dao.setAppState(AppStateEntity(1, id))
    }

    /** Deletes one named profile. If it is the last one, a clean default profile replaces it atomically. */
    suspend fun deleteProfile(id: String) = db.withTransaction {
        val all = dao.getAll()
        val target = all.firstOrNull { it.id == id } ?: return@withTransaction
        val remaining = all.filter { it.id != target.id }
        val state = dao.getAppState()
        if (remaining.isEmpty()) {
            val now = System.currentTimeMillis()
            val newId = UUID.randomUUID().toString()
            dao.delete(target.id)
            dao.insert(ProfileEntity(newId, "پروفایل اصلی", "بانک سوال", now, now))
            dao.setSettings(defaultSettings(newId))
            dao.setAppState(AppStateEntity(1, newId))
        } else {
            dao.delete(target.id)
            if (state?.activeProfileId == target.id) {
                dao.setAppState(AppStateEntity(1, remaining.first().id))
            }
        }
    }

    suspend fun updateSettings(settings: ProfileSettingsEntity) = dao.setSettings(settings)

    suspend fun updateSettings(profileId: String, transform: (ProfileSettingsEntity) -> ProfileSettingsEntity) {
        val current = dao.getSettings(profileId) ?: defaultSettings(profileId)
        dao.setSettings(transform(current))
    }
}
