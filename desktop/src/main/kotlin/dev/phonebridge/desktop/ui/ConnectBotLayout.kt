package dev.phonebridge.desktop.ui

import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.ScrollPaneConstants

/**
 * The one-step "Connect a bot" card: QR plus Copy invite. Short code and invite file sit under
 * More options so the first screen is a single action.
 */
object ConnectBotLayout {
    const val QR_SIZE = 200
    const val COPY_INVITE = "Copy invite"
    const val MORE_OPTIONS = "More options"
    const val SAVE_FILE = "Save invite file"
    const val NEW_INVITE = "New invite"
    const val BACK = "Back"
    const val CENTER_NAME = "connect-bot-center"

    class Actions(
        val copyInvite: () -> Unit,
        val saveFile: () -> Unit,
        val newInvite: () -> Unit,
        val back: () -> Unit,
        val toggleMore: () -> Unit,
    )

    class Views(
        val qrLabel: JLabel,
        val countdownLabel: JLabel,
        val messageLabel: JLabel,
        val codeLabel: JLabel,
        val morePanel: JPanel,
        val remoteLabel: JLabel,
    )

    fun build(views: Views, actions: Actions): JComponent {
        views.qrLabel.horizontalAlignment = JLabel.CENTER
        views.qrLabel.preferredSize = Dimension(QR_SIZE, QR_SIZE)
        views.countdownLabel.font = views.countdownLabel.font.deriveFont(Font.PLAIN, 13f)
        views.messageLabel.font = views.messageLabel.font.deriveFont(Font.PLAIN, 13f)
        views.codeLabel.font = views.codeLabel.font.deriveFont(Font.BOLD, 28f)
        views.remoteLabel.font = views.remoteLabel.font.deriveFont(Font.PLAIN, 12f)
        views.remoteLabel.foreground = Color(0x33, 0x55, 0x33)

        val copy = JButton(COPY_INVITE).apply {
            font = font.deriveFont(Font.BOLD, 16f)
            addActionListener { actions.copyInvite() }
        }
        val more = JButton(MORE_OPTIONS).apply { addActionListener { actions.toggleMore() } }
        val back = JButton(BACK).apply { addActionListener { actions.back() } }

        views.morePanel.layout = BoxLayout(views.morePanel, BoxLayout.Y_AXIS)
        views.morePanel.isVisible = false
        views.morePanel.add(JLabel("Short code"))
        views.morePanel.add(views.codeLabel)
        views.morePanel.add(Box.createVerticalStrut(6))
        views.morePanel.add(JButton(SAVE_FILE).apply { addActionListener { actions.saveFile() } })
        views.morePanel.add(Box.createVerticalStrut(4))
        views.morePanel.add(JButton(NEW_INVITE).apply { addActionListener { actions.newInvite() } })

        val column = JPanel()
        column.layout = BoxLayout(column, BoxLayout.Y_AXIS)
        column.border = BorderFactory.createEmptyBorder(8, 12, 8, 12)
        fun add(component: JComponent) {
            component.alignmentX = JComponent.LEFT_ALIGNMENT
            column.add(component)
        }
        val title = JLabel("Connect a bot")
        title.font = title.font.deriveFont(Font.BOLD, 22f)
        add(title)
        add(Box.createVerticalStrut(4) as JComponent)
        add(JLabel("Show this QR code to a bot on this computer, or copy the invite and paste it to the bot."))
        add(Box.createVerticalStrut(8) as JComponent)
        add(views.remoteLabel)
        add(Box.createVerticalStrut(10) as JComponent)
        views.qrLabel.alignmentX = JComponent.CENTER_ALIGNMENT
        column.add(views.qrLabel)
        add(Box.createVerticalStrut(8) as JComponent)
        add(JLabel("Waiting for your bot…"))
        add(views.countdownLabel)
        add(Box.createVerticalStrut(10) as JComponent)
        copy.alignmentX = JComponent.LEFT_ALIGNMENT
        column.add(copy)
        add(Box.createVerticalStrut(6) as JComponent)
        add(more)
        add(Box.createVerticalStrut(6) as JComponent)
        add(views.morePanel)
        add(Box.createVerticalStrut(8) as JComponent)
        add(views.messageLabel)
        add(Box.createVerticalStrut(8) as JComponent)
        val footer = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
        footer.add(back)
        add(footer)

        val scroll = JScrollPane(
            column,
            ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER,
        )
        scroll.border = BorderFactory.createEmptyBorder()
        scroll.name = CENTER_NAME
        val root = JPanel(BorderLayout())
        root.add(scroll, BorderLayout.CENTER)
        return root
    }
}
