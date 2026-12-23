package com.cnkamsterdam.runpreference

import com.intellij.ide.plugins.RepositoryHelper
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class GitHubUpdateSourceTest : BasePlatformTestCase() {

    fun `test the IDE looks for new versions in the latest GitHub release`() {
        assertContainsElements(
            RepositoryHelper.getCustomPluginRepositoryHosts(),
            "https://github.com/cnkamsterdam/run-preference/releases/latest/download/updatePlugins.xml",
        )
    }
}
