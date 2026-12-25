package dev.phonebridge.desktop.ui

import java.awt.Dimension
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.ScrollPaneConstants

/**
 * Layout for the "Connected bots" card: rows stack from the top-left inside a scrolling viewport.
 *
 * BoxLayout stretches a child up to its maximum height, and a plain JPanel reports an unbounded
 * maximum, so a single bot row used to fill the whole viewport with its label floating in the
 * middle. Rows cap their maximum height at their preferred height; the panel keeps its preferred
 * height only when scrolling is actually needed.
 */
object ConnectedBotsLayout {
    const val LIST_NAME = "connected-bots-list"
    const val SCROLL_NAME = "connected-bots-scroll"
    const val EMPTY_TEXT = "No bots connected yet."

    fun listPanel(): JPanel = JPanel().apply {
        name = LIST_NAME
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        alignmentX = JComponent.LEFT_ALIGNMENT
    }

    fun scrollPane(list: JComponent): JScrollPane = JScrollPane(
        list,
        ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
        ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER,
    ).apply {
        name = SCROLL_NAME
        border = BorderFactory.createTitledBorder("Connected bots")
        preferredSize = Dimension(100, 220)
    }

    fun emptyLabel(): JLabel = JLabel(EMPTY_TEXT).apply {
        alignmentX = JComponent.LEFT_ALIGNMENT
    }

    /** Caps height at the row's preferred height so BoxLayout never stretches one row to fill. */
    fun constrainRow(row: JPanel): JPanel {
        row.alignmentX = JComponent.LEFT_ALIGNMENT
        row.maximumSize = Dimension(Int.MAX_VALUE, row.preferredSize.height)
        return row
    }
}
