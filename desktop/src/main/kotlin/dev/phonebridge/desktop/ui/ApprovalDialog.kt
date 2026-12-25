package dev.phonebridge.desktop.ui

import dev.phonebridge.core.model.PermissionLevel
import dev.phonebridge.core.pairing.PendingApproval
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.Font
import java.awt.Window
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.ButtonGroup
import javax.swing.JButton
import javax.swing.JDialog
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JRadioButton
import javax.swing.SwingUtilities

/**
 * Front-and-centre approval card. Pairing requests used to sit in a table that expired unseen;
 * this dialog is always-on-top and names the bot in plain English.
 */
class ApprovalDialog(
    owner: Window?,
    private val pending: PendingApproval,
    private val onAllow: (PermissionLevel) -> Unit,
    private val onDeny: () -> Unit,
) : JDialog(owner, "Allow this bot?", ModalityType.MODELESS) {
    private val lookOnly = JRadioButton("Look only: see the screen and read notifications")
    private val lookAndControl = JRadioButton("Look and control: also tap, type and open apps")
    private val fullControl = JRadioButton("Full control: also install apps, change settings, run commands and manage files")

    init {
        isAlwaysOnTop = true
        defaultCloseOperation = DO_NOTHING_ON_CLOSE
        val root = JPanel(BorderLayout(12, 12))
        root.border = BorderFactory.createEmptyBorder(18, 20, 18, 20)
        root.background = Color.WHITE

        val title = JLabel("${pending.botName} wants to connect.")
        title.font = title.font.deriveFont(Font.BOLD, 20f)
        val idCheck = JLabel("ID check ${pending.botFingerprint}")
        idCheck.font = idCheck.font.deriveFont(Font.PLAIN, 12f)
        idCheck.foreground = Color(0x55, 0x55, 0x55)
        val prompt = JLabel("What may it do?")
        prompt.font = prompt.font.deriveFont(Font.BOLD, 14f)

        val group = ButtonGroup()
        listOf(lookOnly, lookAndControl, fullControl).forEach {
            group.add(it)
            it.background = Color.WHITE
            it.font = it.font.deriveFont(Font.PLAIN, 13f)
        }
        lookOnly.isEnabled = pending.requestedLevel.allows(PermissionLevel.VIEW)
        lookAndControl.isEnabled = pending.requestedLevel.allows(PermissionLevel.CONTROL)
        fullControl.isEnabled = pending.requestedLevel.allows(PermissionLevel.FULL)
        when (pending.requestedLevel) {
            PermissionLevel.VIEW -> lookOnly.isSelected = true
            PermissionLevel.CONTROL -> lookAndControl.isSelected = true
            PermissionLevel.FULL -> fullControl.isSelected = true
        }

        val levels = JPanel()
        levels.layout = BoxLayout(levels, BoxLayout.Y_AXIS)
        levels.background = Color.WHITE
        levels.add(prompt)
        levels.add(Box.createVerticalStrut(8))
        levels.add(lookOnly)
        levels.add(lookAndControl)
        levels.add(fullControl)

        val buttons = JPanel()
        buttons.background = Color.WHITE
        val allow = JButton("Allow")
        allow.font = allow.font.deriveFont(Font.BOLD, 14f)
        allow.addActionListener {
            onAllow(chosenLevel())
            dispose()
        }
        val deny = JButton("Deny")
        deny.addActionListener {
            onDeny()
            dispose()
        }
        buttons.add(allow)
        buttons.add(deny)

        val header = JPanel()
        header.layout = BoxLayout(header, BoxLayout.Y_AXIS)
        header.background = Color.WHITE
        header.add(title)
        header.add(Box.createVerticalStrut(4))
        header.add(idCheck)

        root.add(header, BorderLayout.NORTH)
        root.add(levels, BorderLayout.CENTER)
        root.add(buttons, BorderLayout.SOUTH)
        contentPane = root
        size = Dimension(520, 320)
        setLocationRelativeTo(owner)
    }

    fun showFront() {
        SwingUtilities.invokeLater {
            isVisible = true
            toFront()
            requestFocus()
        }
    }

    private fun chosenLevel(): PermissionLevel = when {
        fullControl.isSelected -> PermissionLevel.FULL
        lookAndControl.isSelected -> PermissionLevel.CONTROL
        else -> PermissionLevel.VIEW
    }
}
