package com.cnkamsterdam.runpreference

import com.intellij.execution.ExecutionListener
import com.intellij.execution.RunManagerListener
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.ide.ActivityTracker
import com.intellij.openapi.project.Project

/** Keeps the icons in step with the project's run configurations, following them when they are renamed. */
internal class RunConfigurationChangeListener(private val project: Project) : RunManagerListener {

    override fun runConfigurationChanged(settings: RunnerAndConfigurationSettings, existingId: String?) {
        if (existingId != null && existingId != settings.uniqueID) {
            RunIconSettings.getInstance(project).rename(existingId, settings.uniqueID)
        }
        refreshToolbars()
    }

    override fun runConfigurationAdded(settings: RunnerAndConfigurationSettings) = refreshToolbars()

    override fun runConfigurationRemoved(settings: RunnerAndConfigurationSettings) = refreshToolbars()
}

/** The IDE only updates toolbars after user activity, so the running indicators need a nudge. */
internal class ProcessListener : ExecutionListener {

    override fun processStarted(executorId: String, env: ExecutionEnvironment, handler: ProcessHandler) = refreshToolbars()

    override fun processNotStarted(executorId: String, env: ExecutionEnvironment) = refreshToolbars()

    override fun processTerminated(executorId: String, env: ExecutionEnvironment, handler: ProcessHandler, exitCode: Int) =
        refreshToolbars()
}

private fun refreshToolbars() = ActivityTracker.getInstance().inc()
