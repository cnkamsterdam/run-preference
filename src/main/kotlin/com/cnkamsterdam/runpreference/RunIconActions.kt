package com.cnkamsterdam.runpreference

import com.intellij.execution.Executor
import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.impl.ExecutionManagerImpl
import com.intellij.execution.impl.RunDialog
import com.intellij.execution.runners.ExecutionUtil
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionStub
import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.ActionWrapperUtil
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.AnActionWrapper
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.OverridingAction
import com.intellij.openapi.actionSystem.Presentation
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.actionSystem.ex.CustomComponentAction
import com.intellij.openapi.actionSystem.impl.ActionButton
import com.intellij.openapi.actionSystem.impl.ActionButtonWithText
import com.intellij.openapi.actionSystem.impl.ActionManagerImpl
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.ui.PopupHandler
import com.intellij.util.ui.JBUI
import java.awt.Dimension
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Supplier
import javax.swing.JComponent
import javax.swing.JPanel

/** The chosen icons, followed by a Stop and a More button when they take the place of the IDE's widget. */
internal class RunIconsGroup : ActionGroup(), DumbAware {

    // The toolbar recreates a button when its action changes, so equal icons must keep returning the same action.
    private val actions = ConcurrentHashMap<RunIcon, RunIconAction>()
    private val stop by lazy { PlainStopAction(ActionManager.getInstance().getAction(IdeActions.ACTION_STOP_PROGRAM)) }

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun getChildren(e: AnActionEvent?): Array<AnAction> {
        val project = e?.project ?: return EMPTY_ARRAY
        val icons = visibleRunIcons(project).map { icon -> actions.computeIfAbsent(icon) { RunIconAction(it.id, it.label) } }
        if (!replacesIdeWidget(project)) return icons.toTypedArray()
        return (icons + listOfNotNull(stop, e.actionManager.getAction("RunPreference.More"))).toTypedArray()
    }
}

/** Offers what only the IDE's widget had on the toolbar: adding, editing and deleting run configurations. */
internal class MoreRunActionsGroup : DefaultActionGroup(), DumbAware {
    init {
        templatePresentation.putClientProperty(ActionUtil.HIDE_DROPDOWN_ICON, true)
    }
}

/** The IDE's Stop action without its process counter, which the main toolbar would show as an off-center icon. */
internal class PlainStopAction(ideStopAction: AnAction) : AnActionWrapper(ideStopAction) {
    override fun update(e: AnActionEvent) {
        super.update(e)
        e.presentation.icon = AllIcons.Actions.Suspend
    }
}

/** Runs one configuration on click, debugs it on Shift+click and shows [RunIconMenu] on right-click. */
internal class RunIconAction(val id: String, private val label: String?) : DumbAwareAction(), CustomComponentAction {

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val project = e.project
        val settings = project?.let { findRunConfiguration(it, id) }
        if (settings == null) {
            e.presentation.isEnabledAndVisible = false
            return
        }
        val icon = ProgramRunnerUtil.getRawIcon(settings)
        val isRunning = runningProcesses(project, settings).isNotEmpty()
        e.presentation.icon = if (isRunning) ExecutionUtil.withLiveIndicator(icon) else icon
        e.presentation.isVisible = true
        e.presentation.isEnabled = clickExecutor(project, settings, preferDebug = false) != null

        val hint = "Click to run, Shift+click to debug, right-click for more"
        if (label == null) {
            e.presentation.setText(settings.name, false)
            e.presentation.description = hint
        } else {
            // A button with text shows only the description in its tooltip, so the full name goes there.
            e.presentation.setText(label, false)
            e.presentation.description = "${settings.name}: $hint"
        }
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val settings = findRunConfiguration(project, id) ?: return
        val executor = clickExecutor(project, settings, preferDebug = e.inputEvent?.isShiftDown == true) ?: return
        start(project, settings, executor, e.dataContext)
    }

    override fun createCustomComponent(presentation: Presentation, place: String): JComponent {
        val size = Supplier<Dimension> { ActionToolbar.experimentalToolbarMinimumButtonSize() }
        val button =
            if (label == null) ActionButton(this, presentation, place, size)
            else LabelledButton(this, presentation, place, size)
        // The toolbar adds its own "Customize Toolbar" menu only to components without a popup handler.
        PopupHandler.installPopupMenu(button, RunIconMenu(id), "RunPreferencePopup")
        return button
    }

    private class LabelledButton(action: AnAction, presentation: Presentation, place: String, size: Supplier<Dimension>) :
        ActionButtonWithText(action, presentation, place, size) {
        override fun iconTextSpace() = JBUI.scale(5)
    }
}

/** The right-click menu of an icon. */
internal class RunIconMenu(private val id: String) : ActionGroup(), DumbAware {

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun getChildren(e: AnActionEvent?): Array<AnAction> {
        val project = e?.project ?: return EMPTY_ARRAY
        val settings = findRunConfiguration(project, id) ?: return EMPTY_ARRAY
        return buildList {
            supportedExecutors(project, settings).mapTo(this) { StartAction(settings, it) }
            if (runningProcesses(project, settings).isNotEmpty()) add(StopAction(settings))
            add(Separator.create())
            add(EditAction(settings))
            add(RemoveAction(settings))
            listOf("editRunConfigurations", "RunPreference.Configure").mapNotNullTo(this, e.actionManager::getAction)
        }.toTypedArray()
    }

    private class StartAction(private val settings: RunnerAndConfigurationSettings, private val executor: Executor) :
        DumbAwareAction(executor.getStartActionText(settings.name), null, executor.icon) {
        override fun actionPerformed(e: AnActionEvent) {
            start(e.project ?: return, settings, executor, e.dataContext)
        }
    }

    private class StopAction(private val settings: RunnerAndConfigurationSettings) : DumbAwareAction(AllIcons.Actions.Suspend) {
        init {
            templatePresentation.setText("Stop '${settings.name}'", false)
        }

        override fun actionPerformed(e: AnActionEvent) {
            runningProcesses(e.project ?: return, settings).forEach(ExecutionManagerImpl::stopProcess)
        }
    }

    private class EditAction(private val settings: RunnerAndConfigurationSettings) : DumbAwareAction(AllIcons.Actions.Edit) {
        init {
            templatePresentation.setText("Edit '${settings.name}'…", false)
        }

        override fun actionPerformed(e: AnActionEvent) {
            RunDialog.editConfiguration(e.project ?: return, settings, "Edit Run Configuration")
        }
    }

    private class RemoveAction(private val settings: RunnerAndConfigurationSettings) : DumbAwareAction("Remove from Toolbar") {
        override fun actionPerformed(e: AnActionEvent) {
            RunIconSettings.getInstance(e.project ?: return).remove(settings.uniqueID)
        }
    }
}

/** Overrides the IDE's run widget with itself, except that it is hidden while the icons take its place. */
internal class HideableIdeRunWidget : DumbAwareAction(), CustomComponentAction, OverridingAction {

    // An exception from here would leave the user without any right-hand toolbar, including Settings. So if a future
    // IDE changes how its widget works, log that and leave out only the widget.
    private val ideWidget: AnAction? by lazy {
        runCatching {
            val original = (ActionManager.getInstance() as ActionManagerImpl).getBaseAction(this)
            loadIfPlaceholder(checkNotNull(original)).also { check(it is CustomComponentAction) }
        }.getOrElse {
            logger<HideableIdeRunWidget>().error("Cannot show the IDE's run widget", it)
            null
        }
    }

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val project = e.project
        val widget = ideWidget
        if (widget == null || project != null && replacesIdeWidget(project)) {
            e.presentation.isEnabledAndVisible = false
            return
        }
        e.presentation.isEnabledAndVisible = true
        ActionWrapperUtil.update(e, this, widget)
    }

    override fun actionPerformed(e: AnActionEvent) {
        ActionWrapperUtil.actionPerformed(e, this, ideWidget ?: return)
    }

    override fun createCustomComponent(presentation: Presentation, place: String): JComponent =
        (ideWidget as? CustomComponentAction)?.createCustomComponent(presentation, place) ?: JPanel()

    override fun updateCustomComponent(component: JComponent, presentation: Presentation) {
        (ideWidget as? CustomComponentAction)?.updateCustomComponent(component, presentation)
    }
}

private fun replacesIdeWidget(project: Project): Boolean =
    RunIconSettings.getInstance(project).state.hideIdeWidget && visibleRunIcons(project).isNotEmpty()

/** The IDE registers actions as placeholders and loads them on first use, but it doesn't do that for overridden ones. */
internal fun loadIfPlaceholder(action: AnAction): AnAction {
    if (action !is ActionStub) return action
    val classLoader = action.plugin.pluginClassLoader ?: ActionStub::class.java.classLoader
    return Class.forName(action.className, true, classLoader).getDeclaredConstructor().newInstance() as AnAction
}
