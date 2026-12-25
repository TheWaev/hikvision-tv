package app.hikviewtv.nvr

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.nvrDataStore by preferencesDataStore(name = "hikview_tv_prefs")

@Serializable
data class StoredNvrState(
    val profiles: List<NvrProfile> = emptyList(),
    val activeProfileId: String? = null
) {
    val activeProfile: NvrProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
}

class ProfileStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val stateKey = stringPreferencesKey("nvr_state_v1")

    val stateFlow: Flow<StoredNvrState> = context.nvrDataStore.data.map { prefs ->
        val raw = prefs[stateKey]
        if (raw.isNullOrBlank()) {
            StoredNvrState()
        } else {
            runCatching { json.decodeFromString<StoredNvrState>(raw) }
                .getOrDefault(StoredNvrState())
        }
    }

    suspend fun saveProfile(profile: NvrProfile, makeActive: Boolean = true) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            val updated = current.profiles.filterNot { it.id == profile.id } + profile
            val nextActive = if (makeActive) profile.id else (current.activeProfileId ?: profile.id)
            prefs[stateKey] = json.encodeToString(StoredNvrState(updated, nextActive))
        }
    }

    suspend fun deleteProfile(profileId: String) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            val updated = current.profiles.filterNot { it.id == profileId }
            val nextActive = if (current.activeProfileId == profileId) {
                updated.firstOrNull()?.id
            } else {
                current.activeProfileId
            }
            prefs[stateKey] = json.encodeToString(StoredNvrState(updated, nextActive))
        }
    }

    suspend fun setActiveProfile(profileId: String) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            if (current.profiles.any { it.id == profileId }) {
                prefs[stateKey] = json.encodeToString(current.copy(activeProfileId = profileId))
            }
        }
    }

    suspend fun updateActiveGridLayout(layout: GridLayout) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            val active = current.activeProfile ?: return@edit
            val updated = current.profiles.map {
                if (it.id == active.id) it.copy(gridLayout = layout) else it
            }
            prefs[stateKey] = json.encodeToString(current.copy(profiles = updated))
        }
    }

    suspend fun updateActiveGridChannels(channelIds: List<Int>) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            val active = current.activeProfile ?: return@edit
            val updated = current.profiles.map {
                if (it.id == active.id) it.copy(gridChannelIds = channelIds) else it
            }
            prefs[stateKey] = json.encodeToString(current.copy(profiles = updated))
        }
    }

    suspend fun updateActiveAutoCycle(
        enabled: Boolean? = null,
        intervalSeconds: Int? = null
    ) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            val active = current.activeProfile ?: return@edit
            val updated = current.profiles.map {
                if (it.id == active.id) {
                    it.copy(
                        autoCycleEnabled = enabled ?: it.autoCycleEnabled,
                        autoCycleIntervalSeconds = intervalSeconds?.let(::clampAutoCycleSeconds)
                            ?: it.autoCycleIntervalSeconds
                    )
                } else {
                    it
                }
            }
            prefs[stateKey] = json.encodeToString(current.copy(profiles = updated))
        }
    }

    private fun decode(raw: String?): StoredNvrState {
        if (raw.isNullOrBlank()) return StoredNvrState()
        return runCatching { json.decodeFromString<StoredNvrState>(raw) }
            .getOrDefault(StoredNvrState())
    }
}
