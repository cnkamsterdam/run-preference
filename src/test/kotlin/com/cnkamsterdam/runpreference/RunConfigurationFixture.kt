package com.cnkamsterdam.runpreference

import com.intellij.execution.ExecutionManager
import com.intellij.execution.Executor
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationType
import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.configurations.RunConfigurationBase
import com.intellij.execution.configurations.RunConfigurationOptions
import com.intellij.execution.configurations.RunProfile
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RunnerSettings
import com.intellij.execution.process.NopProcessHandler
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.runners.GenericProgramRunner
import com.intellij.execution.runners.ProgramRunner
import com.intellij.execution.runners.RunConfigurationWithSuppressedDefaultRunAction
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindowId
import javax.swing.JComponent
import javax.swing.JPanel

/** Real run configurations whose processes start immediately and only end when they are stopped. */
internal class RunConfigurationFixture(private val project: Project, parent: Disposable) {

    val serviceType = FakeType("FakeService", setOf(ToolWindowId.RUN, ToolWindowId.DEBUG))
    val scriptType = FakeType("FakeScript", setOf(ToolWindowId.RUN))
    val attachType = FakeType("FakeAttach", setOf(ToolWindowId.DEBUG))

    /** Executor ID and configuration name of every started process, in order. */
    val started = mutableListOf<Pair<String, String>>()

    private val runManager = RunManager.getInstance(project)

    init {
        for (type in listOf(serviceType, scriptType, attachType)) {
            ConfigurationType.CONFIGURATION_TYPE_EP.point.registerExtension(type, parent)
        }
        ProgramRunner.PROGRAM_RUNNER_EP.point.registerExtension(FakeRunner(), parent)
        Disposer.register(parent) {
            ExecutionManager.getInstance(project).getRunningProcesses().forEach { it.destroyProcess() }
            runManager.allSettings.forEach(runManager::removeConfiguration)
        }
    }

    fun add(name: String, type: FakeType = serviceType, temporary: Boolean = false): RunnerAndConfigurationSettings {
        val settings = runManager.createConfiguration(name, type.factory)
        settings.isTemporary = temporary
        runManager.addConfiguration(settings)
        return settings
    }

    fun rename(settings: RunnerAndConfigurationSettings, name: String) {
        settings.name = name
        // This is what the Edit Configurations dialog does after changing a name.
        runManager.addConfiguration(settings)
    }

    class FakeType(id: String, val executorIds: Set<String>) : ConfigurationTypeBase(id, id, null, AllIcons.Actions.Execute) {
        val factory: ConfigurationFactory = object : ConfigurationFactory(this) {
            override fun getId(): String = this@FakeType.id
            override fun createTemplateConfiguration(project: Project): RunConfiguration =
                if (ToolWindowId.RUN in executorIds) FakeConfiguration(project, this) else FakeDebugOnlyConfiguration(project, this)
        }

        init {
            addFactory(factory)
        }
    }

    private open class FakeConfiguration(project: Project, factory: ConfigurationFactory) :
        RunConfigurationBase<RunConfigurationOptions>(project, factory, "fake") {

        override fun getState(executor: Executor, environment: ExecutionEnvironment) = RunProfileState { _, _ -> null }

        override fun getConfigurationEditor(): SettingsEditor<out RunConfiguration> = object : SettingsEditor<RunConfiguration>() {
            override fun resetEditorFrom(s: RunConfiguration) = Unit
            override fun applyEditorTo(s: RunConfiguration) = Unit
            override fun createEditor(): JComponent = JPanel()
        }
    }

    /** Like Remote JVM Debug: without this marker the IDE's fallback runner offers Run for every configuration. */
    private class FakeDebugOnlyConfiguration(project: Project, factory: ConfigurationFactory) :
        FakeConfiguration(project, factory), RunConfigurationWithSuppressedDefaultRunAction

    private inner class FakeRunner : GenericProgramRunner<RunnerSettings>() {
        override fun getRunnerId() = "FakeRunner"

        override fun canRun(executorId: String, profile: RunProfile) =
            profile is FakeConfiguration && executorId in (profile.type as FakeType).executorIds

        override fun doExecute(state: RunProfileState, environment: ExecutionEnvironment): RunContentDescriptor {
            started += environment.executor.id to environment.runProfile.name
            return RunContentDescriptor(null, NopProcessHandler(), JPanel(), environment.runProfile.name)
        }
    }
}
