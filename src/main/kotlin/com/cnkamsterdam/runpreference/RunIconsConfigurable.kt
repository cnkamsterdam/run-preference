package com.cnkamsterdam.runpreference

import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.options.BoundSearchableConfigurable
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogPanel
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.ui.AnActionButton
import com.intellij.ui.ColoredListCellRenderer
import com.intellij.ui.ColoredTableCellRenderer
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.dsl.builder.Align
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.table.TableView
import com.intellij.util.ui.ColumnInfo
import com.intellij.util.ui.ListTableModel
import javax.swing.JComponent
import javax.swing.JList
import javax.swing.JTable
import javax.swing.ListSelectionModel
import javax.swing.table.TableCellRenderer

private const val CONFIGURABLE_ID = "com.cnkamsterdam.runpreference.settings"

/** Settings | Tools | Run Preference */
internal class RunIconsConfigurable(private val project: Project) :
    BoundSearchableConfigurable("Run Preference", CONFIGURABLE_ID, CONFIGURABLE_ID) {

    private val settings = RunIconSettings.getInstance(project)
    val table = RunIconsTable(project)

    override fun getHelpTopic(): String? = null

    override fun createPanel(): DialogPanel = panel {
        row {
            comment("These run configurations are shown as icons in the main toolbar, in this order.")
        }
        row {
            cell(table.createComponent())
                .align(Align.FILL)
                .onIsModified { table.entries != settings.state.icons }
                .onReset { table.entries = settings.state.icons }
                .onApply { saveIcons() }
        }.resizableRow()
        row {
            checkBox("Label icons that would look the same")
                .bindSelected({ settings.state.labelLookalikes }, { settings.update(settings.state.copy(labelLookalikes = it)) })
                .onChanged { table.showAutomaticLabels = it.isSelected }
        }
        row {
            checkBox("Replace the IDE's run widget")
                .comment("The IDE's widget is always shown when the list above is empty.")
                .bindSelected({ settings.state.hideIdeWidget }, { settings.update(settings.state.copy(hideIdeWidget = it)) })
        }
    }

    private fun saveIcons() {
        // The IDE discards old temporary configurations, which would make their icons disappear.
        val runManager = RunManager.getInstance(project)
        table.model.items.mapNotNull { it.configuration }.filter { it.isTemporary }.forEach(runManager::makeStable)
        settings.update(settings.state.copy(icons = table.entries))
    }
}

/** An editable, ordered list of the configurations to show. */
internal class RunIconsTable(private val project: Project) {

    /** @property configuration `null` when it does not exist right now, for example on another branch */
    class Row(val id: String, val configuration: RunnerAndConfigurationSettings?, var label: String)

    val model = ListTableModel<Row>(NameColumn(), LabelColumn())
    private val table = TableView(model)

    var showAutomaticLabels = true
        set(value) {
            field = value
            table.repaint()
        }

    var entries: List<RunIconSettings.Entry>
        get() = model.items.map { RunIconSettings.Entry(it.id, it.label) }
        set(value) {
            model.items = value.map { Row(it.id, findRunConfiguration(project, it.id), it.label) }
        }

    fun available(): List<RunnerAndConfigurationSettings> {
        val chosen = model.items.mapTo(HashSet()) { it.id }
        return RunManager.getInstance(project).allSettings.filter { it.uniqueID !in chosen }
    }

    /** Adds [configurations] in the order in which [available] lists them. */
    fun add(configurations: Collection<RunnerAndConfigurationSettings>) {
        model.addRows(available().filter { it in configurations }.map { Row(it.uniqueID, it, "") })
    }

    fun createComponent(): JComponent {
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION)
        table.emptyText.text = "No icons yet"
        table.emptyText.appendSecondaryText("Add run configurations…", SimpleTextAttributes.LINK_PLAIN_ATTRIBUTES) {
            chooseConfigurations { it.showInCenterOf(table) }
        }
        return ToolbarDecorator.createDecorator(table)
            .setAddAction { button: AnActionButton -> chooseConfigurations { it.show(button.preferredPopupPoint) } }
            .setAddActionUpdater { available().isNotEmpty() }
            .createPanel()
    }

    private fun chooseConfigurations(show: (JBPopup) -> Unit) {
        val popup = JBPopupFactory.getInstance().createPopupChooserBuilder(available())
            .setTitle("Add to Toolbar")
            .setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION)
            .setNamerForFiltering { it.name }
            .setRenderer(ConfigurationRenderer())
            .setItemsChosenCallback { add(it) }
            .createPopup()
        show(popup)
    }

    private class ConfigurationRenderer : ColoredListCellRenderer<RunnerAndConfigurationSettings>() {
        override fun customizeCellRenderer(
            list: JList<out RunnerAndConfigurationSettings>,
            value: RunnerAndConfigurationSettings,
            index: Int,
            selected: Boolean,
            hasFocus: Boolean,
        ) {
            icon = ProgramRunnerUtil.getRawIcon(value)
            append(value.name)
        }
    }

    private class NameColumn : ColumnInfo<Row, Row>("Run configuration") {
        override fun valueOf(row: Row) = row

        override fun getRenderer(row: Row): TableCellRenderer = object : ColoredTableCellRenderer() {
            override fun customizeCellRenderer(t: JTable, value: Any?, selected: Boolean, focus: Boolean, r: Int, c: Int) {
                val configuration = row.configuration
                if (configuration != null) {
                    icon = ProgramRunnerUtil.getRawIcon(configuration)
                    append(configuration.name)
                } else {
                    icon = AllIcons.General.Warning
                    append(row.id.substringAfter('.'), SimpleTextAttributes.GRAYED_ATTRIBUTES)
                    append(" not found in this project right now", SimpleTextAttributes.GRAYED_SMALL_ATTRIBUTES)
                }
            }
        }
    }

    private inner class LabelColumn : ColumnInfo<Row, String>("Label (optional)") {
        override fun valueOf(row: Row) = row.label

        override fun isCellEditable(row: Row) = true

        override fun setValue(row: Row, value: String?) {
            row.label = value.orEmpty().trim()
        }

        override fun getRenderer(row: Row): TableCellRenderer = object : ColoredTableCellRenderer() {
            override fun customizeCellRenderer(t: JTable, value: Any?, selected: Boolean, focus: Boolean, r: Int, c: Int) {
                if (row.label.isNotEmpty()) append(row.label)
                else automaticLabel(row)?.let { append(it, SimpleTextAttributes.GRAYED_ATTRIBUTES) }
            }
        }

        private fun automaticLabel(row: Row): String? =
            if (showAutomaticLabels) lookalikeLabels(model.items.mapNotNull { it.configuration })[row.id] else null
    }
}

internal class ConfigureRunIconsAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        ShowSettingsUtil.getInstance().showSettingsDialog(e.project ?: return, RunIconsConfigurable::class.java)
    }
}
