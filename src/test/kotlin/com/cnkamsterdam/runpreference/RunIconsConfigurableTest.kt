package com.cnkamsterdam.runpreference

import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.CommonActionsPanel
import com.intellij.util.ui.UIUtil
import com.cnkamsterdam.runpreference.RunIconSettings.Entry
import com.cnkamsterdam.runpreference.RunIconSettings.State
import javax.swing.JComponent
import javax.swing.JTable

class RunIconsConfigurableTest : BasePlatformTestCase() {

    private lateinit var configurations: RunConfigurationFixture
    private lateinit var page: RunIconsConfigurable
    private lateinit var component: JComponent
    private val settings get() = RunIconSettings.getInstance(project)

    override fun setUp() {
        super.setUp()
        configurations = RunConfigurationFixture(project, testRootDisposable)
        settings.update(State())
    }

    override fun tearDown() {
        try {
            page.disposeUIResources()
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test opens with the saved icons and nothing to apply`() {
        val a = configurations.add("Alpha")
        val b = configurations.add("Beta")
        settings.update(State(listOf(Entry(b.uniqueID, "B"), Entry(a.uniqueID))))

        openPage()

        assertEquals(settings.state.icons, page.table.entries)
        assertFalse(page.isModified)
    }

    fun `test saves added, reordered and labelled icons`() {
        val a = configurations.add("Alpha")
        val b = configurations.add("Beta")
        openPage()

        page.table.add(listOf(a, b))
        page.table.model.exchangeRows(0, 1)
        page.table.model.setValueAt(" first ", 0, 1)
        assertTrue(page.isModified)
        page.apply()

        assertEquals(listOf(Entry(b.uniqueID, "first"), Entry(a.uniqueID)), settings.state.icons)
        assertFalse(page.isModified)
    }

    fun `test adds several configurations in the order in which they were offered`() {
        val all = ('A'..'H').map { configurations.add("Config $it") }
        openPage()

        // The popup reports the chosen items as a set, in no particular order.
        page.table.add(all.shuffled().toSet())

        assertEquals(all.map { it.uniqueID }, page.table.entries.map { it.id })
    }

    fun `test the arrow buttons change the order`() {
        val (a, b, c) = listOf("Alpha", "Beta", "Gamma").map { configurations.add(it) }
        settings.update(State(listOf(a, b, c).map { Entry(it.uniqueID) }))
        openPage()
        val table = UIUtil.findComponentOfType(component, JTable::class.java)!!

        table.setRowSelectionInterval(0, 0)
        press(CommonActionsPanel.Buttons.DOWN)
        assertEquals(listOf(b, a, c).map { it.uniqueID }, page.table.entries.map { it.id })

        press(CommonActionsPanel.Buttons.DOWN)
        assertTrue(page.isModified)
        page.apply()
        assertEquals(listOf(b, c, a).map { it.uniqueID }, settings.state.icons.map { it.id })
    }

    private fun press(button: CommonActionsPanel.Buttons) {
        val action = UIUtil.findComponentOfType(component, CommonActionsPanel::class.java)!!.getAnAction(button)!!
        action.actionPerformed(TestActionEvent.createTestEvent(action))
    }

    fun `test cancelling leaves the saved icons alone`() {
        val a = configurations.add("Alpha")
        openPage()

        page.table.add(listOf(a))
        page.reset()

        assertEmpty(page.table.entries)
        assertEmpty(settings.state.icons)
    }

    fun `test only offers configurations that are not in the list yet`() {
        val a = configurations.add("Alpha")
        val b = configurations.add("Beta")
        openPage()

        page.table.add(listOf(a))

        assertEquals(listOf(b), page.table.available())
    }

    fun `test a temporary configuration is saved so the IDE does not discard it`() {
        val temporary = configurations.add("Temporary", temporary = true)
        openPage()

        page.table.add(listOf(temporary))
        assertTrue(temporary.isTemporary)
        page.apply()

        assertFalse(temporary.isTemporary)
    }

    fun `test keeps an icon whose configuration does not exist right now`() {
        val gone = Entry("FakeService.OnAnotherBranch", "Gone")
        val a = configurations.add("Alpha")
        settings.update(State(listOf(gone)))
        openPage()

        page.table.add(listOf(a))
        page.apply()

        assertEquals(listOf(gone, Entry(a.uniqueID)), settings.state.icons)
    }

    private fun openPage() {
        page = RunIconsConfigurable(project)
        component = page.createComponent()
        page.reset()
    }
}
