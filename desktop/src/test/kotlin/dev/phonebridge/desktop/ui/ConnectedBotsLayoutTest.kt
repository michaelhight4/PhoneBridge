package dev.phonebridge.desktop.ui

import java.awt.BorderLayout
import java.awt.Component
import java.awt.Container
import java.awt.FlowLayout
import javax.swing.Box
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Headless check for the "Connected bots" card: rows sit at the top-left at their natural height
 * and long lists still scroll inside the card, even when the viewport is taller than the list.
 */
class ConnectedBotsLayoutTest {
    private fun build(count: Int): Pair<JScrollPane, JPanel> {
        val list = ConnectedBotsLayout.listPanel()
        if (count == 0) {
            list.add(ConnectedBotsLayout.emptyLabel())
        } else {
            repeat(count) { index ->
                val row = JPanel(BorderLayout(8, 0))
                row.border = javax.swing.BorderFactory.createEmptyBorder(6, 8, 6, 8)
                row.add(JLabel("Bot $index  ·  Look and control  ·  Paired"), BorderLayout.CENTER)
                val buttons = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0))
                buttons.add(JButton("Turn off"))
                buttons.add(JButton("Disconnect"))
                buttons.add(JButton("Remove"))
                row.add(buttons, BorderLayout.EAST)
                list.add(ConnectedBotsLayout.constrainRow(row))
                if (index < count - 1) list.add(Box.createVerticalStrut(6))
            }
        }
        val scroll = ConnectedBotsLayout.scrollPane(list)
        val root = JPanel(BorderLayout())
        root.add(scroll, BorderLayout.CENTER)
        root.setSize(720, 420)
        layoutAll(root)
        return scroll to list
    }

    private fun layoutAll(component: Component) {
        if (component is Container) {
            component.doLayout()
            component.components.forEach(::layoutAll)
        }
    }

    @Test
    fun oneBotRowStartsAtTheTopLeftAtItsNaturalHeight() {
        val (_, list) = build(1)
        val row = list.components.filterIsInstance<JPanel>().single()

        assertEquals(0, row.x, "a single bot row should start at the left edge")
        assertEquals(0, row.y, "a single bot row should start at the top of the card")
        assertTrue(
            row.height <= row.preferredSize.height + 1,
            "the row should not stretch to fill the card: height=${row.height}, preferred=${row.preferredSize.height}",
        )
        assertTrue(list.height > row.height + 100, "the viewport stays tall but the row keeps its height")
    }

    @Test
    fun theEmptyStateIsAlsoTopLeft() {
        val (_, list) = build(0)
        val label = list.components.filterIsInstance<JLabel>().single()
        assertEquals(ConnectedBotsLayout.EMPTY_TEXT, label.text)
        assertEquals(0, label.x)
        assertEquals(0, label.y)
    }

    @Test
    fun aLongListStacksRowsAndScrolls() {
        val (scroll, list) = build(12)
        val rows = list.components.filterIsInstance<JPanel>()
        assertEquals(12, rows.size)
        var previousBottom = -1
        for (row in rows) {
            assertTrue(row.y > previousBottom, "rows should stack downward without overlapping")
            assertTrue(row.y < row.parent.height, "every row should be laid out inside the list")
            assertTrue(row.height <= row.preferredSize.height + 1, "rows keep their natural height")
            previousBottom = row.y + row.height
        }
        assertTrue(
            list.height > scroll.viewport.extentSize.height,
            "a long list should be taller than the viewport so it scrolls",
        )
    }
}
