package com.cnkamsterdam.runpreference

import com.intellij.configurationStore.deserializeState
import com.intellij.configurationStore.serialize
import com.intellij.execution.RunManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.cnkamsterdam.runpreference.RunIconSettings.Entry
import com.cnkamsterdam.runpreference.RunIconSettings.State

class RunIconSettingsTest : BasePlatformTestCase() {

    private lateinit var configurations: RunConfigurationFixture
    private val settings get() = RunIconSettings.getInstance(project)

    override fun setUp() {
        super.setUp()
        configurations = RunConfigurationFixture(project, testRootDisposable)
        settings.update(State())
    }

    fun `test state survives saving and loading in the chosen order`() {
        val state = State(
            icons = listOf(Entry("Type.B", "bee"), Entry("Type.A"), Entry("Type.C")),
            hideIdeWidget = false,
            labelLookalikes = false,
        )

        val saved = serialize(state)!!

        assertEquals(state, deserializeState(saved, State::class.java))
    }

    fun `test a renamed configuration keeps its place and label`() {
        val first = configurations.add("First")
        val second = configurations.add("Second")
        settings.update(State(listOf(Entry(first.uniqueID, "one"), Entry(second.uniqueID))))

        configurations.rename(first, "Renamed")

        assertEquals(listOf(Entry(first.uniqueID, "one"), Entry(second.uniqueID)), settings.state.icons)
        assertTrue(first.uniqueID.contains("Renamed"))
    }

    fun `test a deleted configuration is remembered so it returns with its branch`() {
        val config = configurations.add("Shared")
        settings.update(State(listOf(Entry(config.uniqueID))))

        RunManager.getInstance(project).removeConfiguration(config)
        assertEmpty(visibleRunIcons(project))

        configurations.add("Shared")
        assertEquals(listOf(config.uniqueID), visibleRunIcons(project).map { it.id })
    }

    fun `test icons that share a type get distinguishing labels`() {
        val orders = configurations.add("OrderService")
        val payments = configurations.add("PaymentService")
        val script = configurations.add("Deploy", configurations.scriptType)
        settings.update(State(listOf(Entry(orders.uniqueID), Entry(script.uniqueID), Entry(payments.uniqueID))))

        assertEquals(listOf("OS", null, "PS"), visibleRunIcons(project).map { it.label })
    }

    fun `test a custom label replaces the automatic one`() {
        val orders = configurations.add("OrderService")
        val script = configurations.add("Deploy", configurations.scriptType)
        settings.update(State(listOf(Entry(orders.uniqueID, "Orders"), Entry(script.uniqueID, "Go"))))

        assertEquals(listOf("Orders", "Go"), visibleRunIcons(project).map { it.label })
    }

    fun `test automatic labels can be turned off`() {
        val orders = configurations.add("OrderService")
        val payments = configurations.add("PaymentService")
        settings.update(State(listOf(Entry(orders.uniqueID), Entry(payments.uniqueID)), labelLookalikes = false))

        assertEquals(listOf(null, null), visibleRunIcons(project).map { it.label })
    }
}
