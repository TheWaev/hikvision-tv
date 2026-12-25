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
    val activeProfileId: String? = null,
    val multiNvrMode: Boolean = false,
    val multiNvrConfig: MultiNvrConfig = MultiNvrConfig()
) {
    val activeProfile: NvrProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()

    val effectiveMultiNvrMode: Boolean
        get() = multiNvrMode && profiles.count { it.host.isNotBlank() } >= 2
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
            val existingIdx = current.profiles.indexOfFirst { it.id == profile.id }
            val updated = if (existingIdx >= 0) {
                current.profiles.toMutableList().apply { set(existingIdx, profile) }
            } else {
                current.profiles + profile
            }
            val nextActive = if (makeActive) profile.id else (current.activeProfileId ?: profile.id)
            prefs[stateKey] = json.encodeToString(
                current.copy(
                    profiles = updated,
                    activeProfileId = nextActive,
                    multiNvrMode = if (makeActive) false else current.multiNvrMode
                )
            )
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
            val cleanedRefs = current.multiNvrConfig.selectedCameras.filterNot { it.profileId == profileId }
            val keepMulti = current.multiNvrMode && updated.count { it.host.isNotBlank() } >= 2
            prefs[stateKey] = json.encodeToString(
                current.copy(
                    profiles = updated,
                    activeProfileId = nextActive,
                    multiNvrMode = keepMulti,
                    multiNvrConfig = current.multiNvrConfig.copy(selectedCameras = cleanedRefs)
                )
            )
        }
    }

    suspend fun setActiveProfile(profileId: String) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            if (current.profiles.any { it.id == profileId }) {
                prefs[stateKey] = json.encodeToString(
                    current.copy(activeProfileId = profileId, multiNvrMode = false)
                )
            }
        }
    }

    suspend fun setMultiNvrMode(enabled: Boolean) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            val canEnable = enabled && current.profiles.count { it.host.isNotBlank() } >= 2
            prefs[stateKey] = json.encodeToString(current.copy(multiNvrMode = canEnable))
        }
    }

    suspend fun updateActiveGridLayout(layout: GridLayout) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            if (current.effectiveMultiNvrMode) {
                prefs[stateKey] = json.encodeToString(
                    current.copy(multiNvrConfig = current.multiNvrConfig.copy(gridLayout = layout))
                )
                return@edit
            }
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

    suspend fun updateMultiNvrSelectedCameras(cameras: List<CameraRef>) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            prefs[stateKey] = json.encodeToString(
                current.copy(multiNvrConfig = current.multiNvrConfig.copy(selectedCameras = cameras))
            )
        }
    }

    suspend fun updateActiveAutoCycle(
        enabled: Boolean? = null,
        intervalSeconds: Int? = null
    ) {
        context.nvrDataStore.edit { prefs ->
            val current = decode(prefs[stateKey])
            if (current.effectiveMultiNvrMode) {
                val cfg = current.multiNvrConfig
                prefs[stateKey] = json.encodeToString(
                    current.copy(
                        multiNvrConfig = cfg.copy(
                            autoCycleEnabled = enabled ?: cfg.autoCycleEnabled,
                            autoCycleIntervalSeconds = intervalSeconds?.let(::clampAutoCycleSeconds)
                                ?: cfg.autoCycleIntervalSeconds
                        )
                    )
                )
                return@edit
            }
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
