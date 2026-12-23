package com.cnkamsterdam.runpreference

import com.intellij.execution.ExecutionTargetManager
import com.intellij.execution.Executor
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.compound.CompoundRunConfiguration
import com.intellij.execution.executors.ExecutorGroup
import com.intellij.execution.impl.ExecutionManagerImpl
import com.intellij.execution.impl.RunManagerImpl
import com.intellij.execution.impl.isOfSameType
import com.intellij.execution.runners.ExecutionUtil
import com.intellij.execution.runners.ProgramRunner
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindowId

/** @property label text shown next to the icon, or `null` for just the icon */
internal data class RunIcon(val id: String, val label: String?)

/** The chosen icons whose run configurations currently exist, in the chosen order. */
internal fun visibleRunIcons(project: Project): List<RunIcon> {
    val state = RunIconSettings.getInstance(project).state
    if (state.icons.isEmpty()) return emptyList()

    val settingsById = RunManager.getInstance(project).allSettings.associateBy { it.uniqueID }
    val icons = state.icons.filter { it.id in settingsById }
    val automaticLabels =
        if (state.labelLookalikes) lookalikeLabels(icons.map { settingsById.getValue(it.id) }) else emptyMap()
    return icons.map { RunIcon(it.id, it.label.ifBlank { automaticLabels[it.id] }) }
}

/** Labels by configuration ID, for the configurations that would otherwise show the same icon as another one. */
internal fun lookalikeLabels(configurations: List<RunnerAndConfigurationSettings>): Map<String, String> =
    configurations.groupBy { it.factory }.values
        .filter { it.size > 1 }
        .flatMap { lookalikes -> lookalikes.map { it.uniqueID }.zip(shortLabels(lookalikes.map { it.name })) }
        .toMap()

internal fun findRunConfiguration(project: Project, id: String): RunnerAndConfigurationSettings? =
    RunManager.getInstance(project).allSettings.find { it.uniqueID == id }

/** Every way to start [settings]: run, debug, coverage, profilers and so on. */
internal fun supportedExecutors(project: Project, settings: RunnerAndConfigurationSettings): List<Executor> =
    Executor.EXECUTOR_EXTENSION_NAME.extensionList
        .flatMap { if (it is ExecutorGroup<*>) it.childExecutors() else listOf(it) }
        .filter { it.isApplicable(project) && isSupported(project, it, settings) }

/** The executor for a click: run, or debug when [preferDebug]. Uses the other one if that is all [settings] supports. */
internal fun clickExecutor(project: Project, settings: RunnerAndConfigurationSettings, preferDebug: Boolean): Executor? {
    val ids = listOf(ToolWindowId.RUN, ToolWindowId.DEBUG)
    return (if (preferDebug) ids.reversed() else ids)
        .mapNotNull { id -> Executor.EXECUTOR_EXTENSION_NAME.extensionList.find { it.id == id } }
        .firstOrNull { isSupported(project, it, settings) }
}

private fun isSupported(project: Project, executor: Executor, settings: RunnerAndConfigurationSettings): Boolean {
    val target = ExecutionTargetManager.getActiveTarget(project)
    val parts = withoutCompounds(project, settings).map { it.configuration }
    return parts.isNotEmpty() && parts.all {
        ProgramRunner.getRunner(executor.id, it) != null && ExecutionTargetManager.canRun(it, target)
    }
}

/** Starts [settings] and selects it, so the IDE's Run and Debug shortcuts repeat it. */
internal fun start(project: Project, settings: RunnerAndConfigurationSettings, executor: Executor, context: DataContext) {
    RunManager.getInstance(project).selectedConfiguration = settings
    for (part in withoutCompounds(project, settings)) {
        ExecutionUtil.doRunConfiguration(part, executor, null, null, context)
    }
}

internal fun runningProcesses(project: Project, settings: RunnerAndConfigurationSettings): List<RunContentDescriptor> {
    val executionManager = ExecutionManagerImpl.getInstanceIfCreated(project) ?: return emptyList()
    val parts = withoutCompounds(project, settings)
    // isOfSameType also recognizes configurations that the IDE hands over to a build tool, such as Gradle.
    return executionManager.getRunningDescriptors { running -> parts.any { running.isOfSameType(it) } }
}

private fun withoutCompounds(project: Project, settings: RunnerAndConfigurationSettings): List<RunnerAndConfigurationSettings> {
    val compound = settings.configuration as? CompoundRunConfiguration ?: return listOf(settings)
    val runManager = RunManagerImpl.getInstanceImpl(project)
    // Unlike the compound's other accessors, this one also works before the compound has resolved its parts.
    return compound.getConfigurationsWithTargets(runManager).keys
        .mapNotNull(runManager::findSettings)
        .flatMap { withoutCompounds(project, it) }
}
