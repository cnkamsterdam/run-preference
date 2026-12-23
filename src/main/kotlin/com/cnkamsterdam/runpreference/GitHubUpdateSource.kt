package com.cnkamsterdam.runpreference

import com.intellij.openapi.updateSettings.impl.UpdateSettingsProvider

/** Makes the IDE look for new versions of this plugin in its latest GitHub release. */
internal class GitHubUpdateSource : UpdateSettingsProvider {
    override fun getPluginRepositories() =
        listOf("https://github.com/cnkamsterdam/run-preference/releases/latest/download/updatePlugins.xml")
}
