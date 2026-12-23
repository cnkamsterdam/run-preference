package com.cnkamsterdam.runpreference

import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.compound.CompoundRunConfiguration
import com.intellij.execution.compound.CompoundRunConfigurationType
import com.intellij.icons.AllIcons
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionStub
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.Presentation
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.actionSystem.ex.CustomComponentAction
import com.intellij.openapi.actionSystem.impl.ActionButton
import com.intellij.openapi.actionSystem.impl.ActionButtonWithText
import com.intellij.openapi.actionSystem.impl.ActionToolbarImpl
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindowId
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.IconManager
import com.intellij.ui.PopupHandler
import com.intellij.ui.icons.CoreIconManager
import com.cnkamsterdam.runpreference.RunIconSettings.Entry
import com.cnkamsterdam.runpreference.RunIconSettings.State
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import javax.swing.JPanel

private const val RUN = ToolWindowId.RUN
private const val DEBUG = ToolWindowId.DEBUG
private const val IDE_WIDGET = "NewUiRunWidget"
private const val MORE = "RunPreference.More"
private const val EDIT_CONFIGURATIONS = "editRunConfigurations"

class RunIconsToolbarTest : BasePlatformTestCase() {

    private lateinit var configurations: RunConfigurationFixture
    private val actionManager get() = ActionManager.getInstance()

    override fun setUp() {
        super.setUp()
        configurations = RunConfigurationFixture(project, testRootDisposable)
        RunIconSettings.getInstance(project).update(State())
    }

    // region Toolbar contents

    fun `test the IDE widget is shown until something is selected`() {
        configurations.add("Orders")

        val ids = mainToolbarActionIds()

        assertContainsElements(ids, IDE_WIDGET)
        assertDoesntContain(ids, MORE)
        assertEmpty(buttons().filter { it.action is PlainStopAction })
    }

    fun `test selected configurations replace the IDE widget in the chosen order`() {
        val a = configurations.add("Alpha")
        val b = configurations.add("Beta", configurations.scriptType)
        configurations.add("NotSelected")

        select(b, a)

        assertEquals(listOf("Beta", "Alpha"), iconButtons().map { it.presentation.text })
        assertDoesntContain(mainToolbarActionIds(), IDE_WIDGET)
    }

    fun `test the IDE widget can be kept next to the icons`() {
        val a = configurations.add("Alpha")
        RunIconSettings.getInstance(project).update(State(listOf(Entry(a.uniqueID)), hideIdeWidget = false))

        assertSize(1, iconButtons())
        assertContainsElements(mainToolbarActionIds(), IDE_WIDGET)
        assertDoesntContain(mainToolbarActionIds(), MORE)
        assertEmpty(buttons().filter { it.action is PlainStopAction })
    }

    fun `test the IDE widget returns when the only selected configuration is deleted`() {
        val a = configurations.add("Alpha")
        select(a)
        RunManager.getInstance(project).removeConfiguration(a)

        assertContainsElements(mainToolbarActionIds(), IDE_WIDGET)
    }

    fun `test the IDE widget is loaded when the IDE has only registered a placeholder for it`() {
        val corePlugin = PluginManagerCore.getPlugin(PluginManagerCore.CORE_ID)!!
        val widgetClass = "com.intellij.execution.ui.RedesignedRunToolbarWrapper"
        val placeholder = ActionStub(widgetClass, IDE_WIDGET, corePlugin, null, null) { Presentation.newTemplatePresentation() }

        val widget = loadIfPlaceholder(placeholder)

        assertEquals(widgetClass, widget.javaClass.name)
        assertInstanceOf(widget, CustomComponentAction::class.java)
        assertSame(widget, loadIfPlaceholder(widget))
    }

    fun `test the stop button follows the icons and is disabled while nothing runs`() {
        select(configurations.add("Alpha"))

        val stop = buttons().last { it.action is RunIconAction || it.action is PlainStopAction }

        assertInstanceOf(stop.action, PlainStopAction::class.java)
        assertFalse(stop.isEnabled)
    }

    fun `test run configurations can be added and deleted from the button after stop`() {
        select(configurations.add("Alpha"))

        val actions = mainToolbar().actions
        val more = actions[actions.indexOfFirst { it is PlainStopAction } + 1]

        assertEquals(MORE, actionManager.getId(more))
        val children = (more as ActionGroup).getChildren(event(more))
        assertEquals(listOf(EDIT_CONFIGURATIONS, "RunPreference.Configure"), children.map(actionManager::getId))
    }

    fun `test the stop button keeps the plain icon when the IDE adds a counter to it`() {
        val counting = object : AnAction() {
            override fun update(e: AnActionEvent) {
                e.presentation.icon = AllIcons.General.Warning
                e.presentation.isEnabled = false
            }

            override fun actionPerformed(e: AnActionEvent) = Unit
        }
        val action = PlainStopAction(counting)

        val presentation = event(action).also(action::update).presentation

        assertSame(AllIcons.Actions.Suspend, presentation.icon)
        assertFalse(presentation.isEnabled)
    }

    fun `test lookalike icons are buttons with text`() {
        select(configurations.add("OrderService"), configurations.add("PaymentService"))

        val buttons = iconButtons()

        assertTrue(buttons.all { it is ActionButtonWithText })
        assertEquals(listOf("OS", "PS"), buttons.map { it.presentation.text })
    }

    // endregion

    // region Clicking

    fun `test click runs the configuration and selects it for the run shortcut`() {
        val a = configurations.add("Alpha")
        val b = configurations.add("Beta")
        select(a, b)

        click(b)

        assertEquals(listOf(RUN to "Beta"), configurations.started)
        assertSame(b, RunManager.getInstance(project).selectedConfiguration)
    }

    fun `test shift click debugs`() {
        val a = configurations.add("Alpha")
        select(a)

        click(a, InputEvent.SHIFT_DOWN_MASK)

        assertEquals(listOf(DEBUG to "Alpha"), configurations.started)
    }

    fun `test click debugs a configuration that can only be debugged`() {
        val a = configurations.add("Attach", configurations.attachType)
        select(a)

        click(a)

        assertEquals(listOf(DEBUG to "Attach"), configurations.started)
    }

    fun `test shift click runs a configuration that cannot be debugged`() {
        val a = configurations.add("Script", configurations.scriptType)
        select(a)

        click(a, InputEvent.SHIFT_DOWN_MASK)

        assertEquals(listOf(RUN to "Script"), configurations.started)
    }

    fun `test the icon changes only while its own configuration runs`() {
        useRealIcons()
        val a = configurations.add("Alpha")
        val b = configurations.add("Beta", configurations.scriptType)
        select(a, b)
        val (idleA, idleB) = iconButtons().map { it.presentation.icon }

        click(a)
        val (runningA, stillIdleB) = iconButtons().map { it.presentation.icon }
        assertFalse(idleA == runningA)
        assertEquals(idleB, stillIdleB)

        stop(a)
        assertEquals(idleA, iconButtons().first().presentation.icon)
    }

    fun `test a compound runs and stops its parts`() {
        val a = configurations.add("Alpha")
        val b = configurations.add("Beta")
        val compound = addCompound("Everything", a, b)
        select(compound)

        click(compound, expectedStarts = 2)
        assertSameElements(configurations.started, RUN to "Alpha", RUN to "Beta")
        assertSize(2, runningProcesses(project, compound))

        stop(compound)
        assertEmpty(runningProcesses(project, compound))
    }

    // endregion

    // region Right-click menu

    fun `test right click is handled by the icon and not by the toolbar customization menu`() {
        select(configurations.add("Alpha"))

        assertSize(1, iconButtons().single().mouseListeners.filterIsInstance<PopupHandler>())
    }

    fun `test the menu offers the executors that support the configuration`() {
        val service = configurations.add("Service")
        val script = configurations.add("Script", configurations.scriptType)

        assertContainsElements(menuTexts(service), "Run 'Service'", "Debug 'Service'")
        assertContainsElements(menuTexts(script), "Run 'Script'")
        assertDoesntContain(menuTexts(script), "Debug 'Script'")
    }

    fun `test the menu offers stop only while running`() {
        val a = configurations.add("Alpha")
        select(a)
        assertDoesntContain(menuTexts(a), "Stop 'Alpha'")

        click(a)
        assertContainsElements(menuTexts(a), "Stop 'Alpha'")

        stop(a)
        assertDoesntContain(menuTexts(a), "Stop 'Alpha'")
    }

    fun `test the menu leads to all run configurations`() {
        val a = configurations.add("Alpha")

        assertContainsElements(menuActions(a).mapNotNull(actionManager::getId), EDIT_CONFIGURATIONS)
    }

    fun `test the menu can remove the icon`() {
        val a = configurations.add("Alpha")
        val b = configurations.add("Beta")
        select(a, b)

        perform(menuActions(a).single { textOf(it) == "Remove from Toolbar" })

        assertEquals(listOf(Entry(b.uniqueID)), RunIconSettings.getInstance(project).state.icons)
    }

    // endregion

    /** Tests use dummy icons by default, which are all equal. */
    private fun useRealIcons() {
        IconManager.activate(CoreIconManager())
        Disposer.register(testRootDisposable) { IconManager.deactivate() }
    }

    private fun select(vararg settings: RunnerAndConfigurationSettings) {
        RunIconSettings.getInstance(project).update(State(settings.map { Entry(it.uniqueID) }))
    }

    /** Adds a compound in the state it has right after opening a project, when it hasn't resolved its parts yet. */
    private fun addCompound(name: String, vararg parts: RunnerAndConfigurationSettings): RunnerAndConfigurationSettings {
        val runManager = RunManager.getInstance(project)
        val original = runManager.createConfiguration(name, CompoundRunConfigurationType::class.java)
        (original.configuration as CompoundRunConfiguration).setConfigurationsWithoutTargets(parts.map { it.configuration })
        val compound = runManager.createConfiguration(original.configuration.clone(), original.factory)
        runManager.addConfiguration(compound)
        return compound
    }

    /** Builds the real right-hand main toolbar from the registered action groups. */
    private fun mainToolbar(): ActionToolbarImpl {
        val group = actionManager.getAction("MainToolbarRight") as ActionGroup
        val toolbar = actionManager.createActionToolbar(ActionPlaces.MAIN_TOOLBAR, group, true) as ActionToolbarImpl
        toolbar.targetComponent = JPanel()
        PlatformTestUtil.waitForFuture(toolbar.updateActionsAsync())
        return toolbar
    }

    private fun mainToolbarActionIds(): List<String> = mainToolbar().actions.mapNotNull(actionManager::getId)

    private fun buttons(): List<ActionButton> = mainToolbar().component.components.filterIsInstance<ActionButton>()

    private fun iconButtons(): List<ActionButton> = buttons().filter { it.action is RunIconAction }

    private fun click(settings: RunnerAndConfigurationSettings, modifiers: Int = 0, expectedStarts: Int = 1) {
        val button = iconButtons().single { (it.action as RunIconAction).id == settings.uniqueID }
        perform(button.action, MouseEvent(button, MouseEvent.MOUSE_RELEASED, 0, modifiers, 0, 0, 1, false))
        PlatformTestUtil.waitWithEventsDispatching(
            "${settings.name} did not start",
            { runningProcesses(project, settings).size == expectedStarts },
            10,
        )
    }

    private fun stop(settings: RunnerAndConfigurationSettings) {
        perform(menuActions(settings).single { textOf(it) == "Stop '${settings.name}'" })
        PlatformTestUtil.waitWithEventsDispatching(
            "${settings.name} did not stop",
            { runningProcesses(project, settings).isEmpty() },
            10,
        )
    }

    private fun menuActions(settings: RunnerAndConfigurationSettings): List<AnAction> {
        val menu = RunIconMenu(settings.uniqueID)
        return menu.getChildren(event(menu)).filter { it !is Separator }
    }

    private fun menuTexts(settings: RunnerAndConfigurationSettings): List<String> = menuActions(settings).map(::textOf)

    private fun textOf(action: AnAction): String = event(action).also(action::update).presentation.text

    private fun perform(action: AnAction, input: InputEvent? = null) = action.actionPerformed(event(action, input))

    private fun event(action: AnAction, input: InputEvent? = null): AnActionEvent {
        val presentation = Presentation().apply { copyFrom(action.templatePresentation) }
        val context = SimpleDataContext.getProjectContext(project)
        return AnActionEvent.createEvent(context, presentation, ActionPlaces.MAIN_TOOLBAR, ActionUiKind.TOOLBAR, input)
    }
}
