package com.cnkamsterdam.runpreference

import com.intellij.ide.ActivityTracker
import com.intellij.openapi.components.SerializablePersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.util.xmlb.annotations.Attribute
import com.intellij.util.xmlb.annotations.OptionTag
import com.intellij.util.xmlb.annotations.Tag
import com.intellij.util.xmlb.annotations.XCollection

/** The user's choice of toolbar icons. Kept in workspace.xml, so it is personal and per project. */
@Service(Service.Level.PROJECT)
@State(name = "RunPreference", storages = [Storage(StoragePathMacros.WORKSPACE_FILE)])
internal class RunIconSettings : SerializablePersistentStateComponent<RunIconSettings.State>(State()) {

    /** @property id the run configuration's `uniqueID`; it may not exist right now, for example on another branch */
    @Tag("icon")
    data class Entry(
        @JvmField @Attribute val id: String = "",
        @JvmField @Attribute val label: String = "",
    )

    // The serializer silently skips read-only fields that have no annotation.
    data class State(
        @JvmField @XCollection(style = XCollection.Style.v2) val icons: List<Entry> = emptyList(),
        @JvmField @OptionTag val hideIdeWidget: Boolean = true,
        @JvmField @OptionTag val labelLookalikes: Boolean = true,
    )

    fun update(newState: State) = change { newState }

    fun rename(oldId: String, newId: String) = change { state ->
        state.copy(icons = state.icons.map { if (it.id == oldId) it.copy(id = newId) else it }.distinctBy { it.id })
    }

    fun remove(id: String) = change { state -> state.copy(icons = state.icons.filterNot { it.id == id }) }

    private fun change(transform: (State) -> State) {
        updateState(transform)
        ActivityTracker.getInstance().inc()
    }

    companion object {
        fun getInstance(project: Project): RunIconSettings = project.service()
    }
}
