package io.github.kail3.fhemgo.core.data.instance

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Remembers the instance the user worked with last, so the app opens it on start (INS-04). */
interface ActiveInstanceStore {

    val activeId: StateFlow<InstanceId?>

    fun setActive(id: InstanceId)
}

/** Kept in plain preferences: the id is no secret and may go into the backup. */
@Singleton
class PreferencesActiveInstanceStore @Inject constructor(
    @ApplicationContext context: Context,
) : ActiveInstanceStore {

    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val current = MutableStateFlow(preferences.getString(KEY_ACTIVE, null)?.let(::InstanceId))

    override val activeId: StateFlow<InstanceId?> = current.asStateFlow()

    override fun setActive(id: InstanceId) {
        current.value = id
        preferences.edit { putString(KEY_ACTIVE, id.value) }
    }

    companion object {
        /** Also referenced by the backup rules in the app module. */
        const val FILE_NAME = "session"
        private const val KEY_ACTIVE = "active_instance"
    }
}
