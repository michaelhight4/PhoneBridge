package dev.phonebridge.desktop.ui

import dev.phonebridge.core.model.PairingOffer
import dev.phonebridge.core.model.PermissionLevel
import dev.phonebridge.core.pairing.BotRecord
import dev.phonebridge.core.pairing.PendingApproval
import dev.phonebridge.desktop.app.DesktopBridge
import dev.phonebridge.desktop.app.HeartHost
import dev.phonebridge.desktop.app.RelayResult
import dev.phonebridge.desktop.state.DesktopSnapshot
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.nio.file.Path
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComponent
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JPasswordField
import javax.swing.JRadioButton
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.KeyStroke
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * One home screen: status, Connect a bot, Stop all bots, and the connected bots. Activity and
 * Settings are secondary pages. Pairing requests open [ApprovalDialog] instead of a buried table.
 */
class MainWindow(
    private val bridge: DesktopBridge,
    private val onHide: () -> Unit,
) {
    private val frame = JFrame("PhoneBridge")
    private val cards = CardLayout()
    private val pages = JPanel(cards)

    private val statusBanner = JLabel("Starting…")
    private val remoteBanner = JLabel(" ")
    private val botsPanel = JPanel()
    private val connectButton = JButton("Connect a bot")
    private val stopButton = JButton("Stop all bots")

    private val qrLabel = JLabel()
    private val countdownLabel = JLabel(" ")
    private val pairingMessage = JLabel(" ")
    private val codeLabel = JLabel(" ")
    private val morePanel = JPanel()
    private val remoteLabel = JLabel(" ")
    private var currentOffer: PairingOffer? = null

    private val logArea = JTextArea()
    private val relayThisPc = JRadioButton("This PC", true)
    private val relayCustom = JRadioButton("Custom connection")
    private val relayUrlField = JTextField()
    private val relayPinField = JPasswordField()
    private val relayStatus = JLabel(" ")
    private val remoteAccessBox = JCheckBox("Let bots connect from anywhere", true)
    private val startWithWindowsBox = JCheckBox("Start PhoneBridge when Windows starts", true)

    private val shownApprovals = mutableSetOf<String>()
    private var approvalDialog: ApprovalDialog? = null

    private val timer = Timer(1_000) { tick() }

    init {
        frame.iconImage = Branding.appImage(64)
        frame.defaultCloseOperation = JFrame.DO_NOTHING_ON_CLOSE
        frame.addWindowListener(object : WindowAdapter() {
            override fun windowClosing(event: WindowEvent) = onHide()
        })
        frame.contentPane = buildContent()
        frame.size = Dimension(760, 640)
        frame.minimumSize = Dimension(640, 520)
        frame.setLocationRelativeTo(null)
        frame.rootPane.registerKeyboardAction(
            { onHide() },
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
            JComponent.WHEN_IN_FOCUSED_WINDOW,
        )
        timer.start()
        refreshHome()
    }

    fun showWindow() {
        SwingUtilities.invokeLater {
            frame.isVisible = true
            frame.toFront()
            refreshHome()
        }
    }

    fun hideWindow() {
        SwingUtilities.invokeLater { frame.isVisible = false }
    }

    fun showHome() = showPage(HOME)

    fun showConnect() {
        SwingUtilities.invokeLater {
            showPage(CONNECT)
            ensureOffer()
        }
    }

    fun showActivity() = showPage(ACTIVITY)

    fun showSettings() = showPage(SETTINGS)

    /** Kept so the tray can still open a named page. 0 home, 1 connect, 2 unused, 3 activity. */
    fun focusTab(index: Int) {
        when (index) {
            1 -> showConnect()
            3 -> showActivity()
            else -> {
                showHome()
                showWindow()
            }
        }
    }

    fun dispose() {
        timer.stop()
        SwingUtilities.invokeLater {
            approvalDialog?.dispose()
            frame.dispose()
        }
    }

    fun refreshSnapshot(snapshot: DesktopSnapshot) {
        statusBanner.text = plainStatus(snapshot)
        remoteBanner.text = bridge.remoteStatus().indicator
        paintBanner(snapshot)
        reloadBots()
        maybeShowApproval()
    }

    fun onPairingRequest(pending: PendingApproval) {
        SwingUtilities.invokeLater {
            showWindow()
            frame.toFront()
            presentApproval(pending)
        }
    }

    private fun buildContent(): JComponent {
        pages.add(homePage(), HOME)
        pages.add(connectPage(), CONNECT)
        pages.add(activityPage(), ACTIVITY)
        pages.add(settingsPage(), SETTINGS)
        return pages
    }

    private fun homePage(): JComponent {
        val root = JPanel(BorderLayout(0, 12))
        root.border = BorderFactory.createEmptyBorder(18, 20, 18, 20)
        root.background = Color(0xF7, 0xF8, 0xFA)

        statusBanner.font = statusBanner.font.deriveFont(Font.BOLD, 22f)
        statusBanner.isOpaque = true
        statusBanner.border = BorderFactory.createEmptyBorder(14, 16, 14, 16)
        remoteBanner.font = remoteBanner.font.deriveFont(Font.PLAIN, 13f)
        remoteBanner.border = BorderFactory.createEmptyBorder(6, 4, 0, 4)

        val header = JPanel()
        header.layout = BoxLayout(header, BoxLayout.Y_AXIS)
        header.isOpaque = false
        statusBanner.alignmentX = JComponent.LEFT_ALIGNMENT
        remoteBanner.alignmentX = JComponent.LEFT_ALIGNMENT
        header.add(statusBanner)
        header.add(remoteBanner)

        connectButton.font = connectButton.font.deriveFont(Font.BOLD, 16f)
        connectButton.addActionListener { showConnect() }
        stopButton.font = stopButton.font.deriveFont(Font.BOLD, 16f)
        stopButton.background = Color(0xC6, 0x28, 0x28)
        stopButton.foreground = Color.WHITE
        stopButton.isOpaque = true
        stopButton.addActionListener { stopAllBots() }

        val actions = JPanel()
        actions.layout = BoxLayout(actions, BoxLayout.Y_AXIS)
        actions.isOpaque = false
        connectButton.alignmentX = JComponent.LEFT_ALIGNMENT
        stopButton.alignmentX = JComponent.LEFT_ALIGNMENT
        connectButton.maximumSize = Dimension(Int.MAX_VALUE, 44)
        stopButton.maximumSize = Dimension(Int.MAX_VALUE, 44)
        actions.add(connectButton)
        actions.add(Box.createVerticalStrut(8))
        actions.add(stopButton)

        botsPanel.layout = BoxLayout(botsPanel, BoxLayout.Y_AXIS)
        botsPanel.isOpaque = false
        val botsScroll = JScrollPane(botsPanel)
        botsScroll.border = BorderFactory.createTitledBorder("Connected bots")
        botsScroll.preferredSize = Dimension(100, 220)

        val secondary = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0))
        secondary.isOpaque = false
        secondary.add(JButton("Activity").apply { addActionListener { showActivity() } })
        secondary.add(JButton("Settings").apply { addActionListener { showSettings() } })

        val center = JPanel(BorderLayout(0, 12))
        center.isOpaque = false
        center.add(actions, BorderLayout.NORTH)
        center.add(botsScroll, BorderLayout.CENTER)
        center.add(secondary, BorderLayout.SOUTH)

        root.add(header, BorderLayout.NORTH)
        root.add(center, BorderLayout.CENTER)
        return root
    }

    private fun connectPage(): JComponent = ConnectBotLayout.build(
        ConnectBotLayout.Views(qrLabel, countdownLabel, pairingMessage, codeLabel, morePanel, remoteLabel),
        ConnectBotLayout.Actions(
            copyInvite = ::copyInvite,
            saveFile = ::saveInviteFile,
            newInvite = ::newOffer,
            back = { showHome() },
            toggleMore = { morePanel.isVisible = !morePanel.isVisible; morePanel.revalidate() },
        ),
    )

    private fun activityPage(): JComponent {
        val panel = JPanel(BorderLayout(8, 8))
        panel.border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
        logArea.isEditable = false
        logArea.font = Font(Font.MONOSPACED, Font.PLAIN, 12)
        panel.add(JLabel("Activity").apply { font = font.deriveFont(Font.BOLD, 20f) }, BorderLayout.NORTH)
        panel.add(JScrollPane(logArea), BorderLayout.CENTER)
        val controls = JPanel(FlowLayout(FlowLayout.LEFT, 6, 6))
        controls.add(JButton("Back").apply { addActionListener { showHome() } })
        controls.add(JButton("Refresh").apply { addActionListener { reloadLog() } })
        controls.add(JButton("Clear").apply { addActionListener { clearLog() } })
        panel.add(controls, BorderLayout.SOUTH)
        return panel
    }

    private fun settingsPage(): JComponent {
        val panel = JPanel(GridBagLayout())
        panel.border = BorderFactory.createEmptyBorder(16, 16, 16, 16)
        val constraints = GridBagConstraints()
        constraints.insets = Insets(4, 4, 4, 4)
        constraints.anchor = GridBagConstraints.WEST
        constraints.gridx = 0
        constraints.gridy = 0
        constraints.gridwidth = 2

        val title = JLabel("Settings")
        title.font = title.font.deriveFont(Font.BOLD, 20f)
        panel.add(title, constraints)
        constraints.gridy++
        panel.add(remoteAccessBox, constraints)
        constraints.gridy++
        panel.add(startWithWindowsBox, constraints)
        constraints.gridy++
        panel.add(
            JButton("Save remote access").apply { addActionListener { saveRemoteAccess() } },
            constraints,
        )
        constraints.gridy++
        panel.add(JLabel("Advanced connection"), constraints)
        constraints.gridy++
        val hostGroup = javax.swing.ButtonGroup()
        hostGroup.add(relayThisPc)
        hostGroup.add(relayCustom)
        val hostPanel = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
        hostPanel.add(relayThisPc)
        hostPanel.add(relayCustom)
        panel.add(hostPanel, constraints)
        constraints.gridy++
        relayUrlField.columns = 32
        relayPinField.columns = 32
        val urlRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
        urlRow.add(JLabel("Connection URL"))
        urlRow.add(relayUrlField)
        panel.add(urlRow, constraints)
        constraints.gridy++
        val pinRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
        pinRow.add(JLabel("Certificate pin"))
        pinRow.add(relayPinField)
        panel.add(pinRow, constraints)
        constraints.gridy++
        val buttons = JPanel(FlowLayout(FlowLayout.LEFT, 6, 6))
        buttons.add(JButton("Apply").apply { addActionListener { applyRelaySettings() } })
        buttons.add(JButton("Use this device for connections").apply { addActionListener { moveHeartHere() } })
        buttons.add(JButton("Back").apply { addActionListener { showHome() } })
        panel.add(buttons, constraints)
        constraints.gridy++
        panel.add(relayStatus, constraints)
        constraints.gridy++
        panel.add(JLabel("Device ID check: ${bridge.fingerprint()}"), constraints)

        val settings = bridge.settings()
        remoteAccessBox.isSelected = settings.remoteAccess
        startWithWindowsBox.isSelected = settings.startWithWindows
        if (settings.host == HeartHost.CUSTOM_URL) {
            relayCustom.isSelected = true
            relayUrlField.text = settings.url.orEmpty()
            relayPinField.text = settings.tlsPin.orEmpty()
        }
        return panel
    }

    private fun showPage(name: String) {
        SwingUtilities.invokeLater {
            cards.show(pages, name)
            frame.isVisible = true
            frame.toFront()
            if (name == ACTIVITY) reloadLog()
            if (name == CONNECT) ensureOffer()
            refreshHome()
        }
    }

    private fun ensureOffer() {
        if (currentOffer == null) newOffer()
    }

    private fun newOffer() {
        pairingMessage.text = "Preparing a reachable invite…"
        Thread {
            val offer = bridge.createOffer()
            SwingUtilities.invokeLater {
                if (offer == null) {
                    pairingMessage.text = "PhoneBridge is still starting. Try Connect a bot again in a moment."
                    return@invokeLater
                }
                currentOffer = offer
                codeLabel.text = offer.code
                qrLabel.icon = ImageIcon(QrCode.image(bridge.pairingLink(offer), ConnectBotLayout.QR_SIZE - 12))
                remoteLabel.text = bridge.remoteStatus().indicator
                pairingMessage.text = "Copy the invite and paste it to your bot. Nothing is allowed until you tap Allow."
            }
        }.apply { isDaemon = true; name = "pb-create-offer"; start() }
    }

    private fun copyInvite() {
        val offer = currentOffer ?: return
        val selection = java.awt.datatransfer.StringSelection(bridge.inviteMessage(offer))
        java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, null)
        pairingMessage.text = "Invite copied. Paste it to your bot, then wait for the approval prompt."
    }

    private fun saveInviteFile() {
        val offer = currentOffer ?: return
        val chooser = JFileChooser()
        chooser.fileFilter = FileNameExtensionFilter("PhoneBridge invite file", "pbpair")
        chooser.selectedFile = java.io.File("phonebridge-${offer.code.replace('-', '_')}.pbpair")
        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return
        val target = chooser.selectedFile.toPath()
        try {
            bridge.savePairingFile(offer, Path.of(target.toString()))
            pairingMessage.text = "Saved ${target.fileName}."
        } catch (e: Exception) {
            pairingMessage.text = "Could not save the file: ${e.message}"
        }
    }

    private fun stopAllBots() {
        bridge.kickEveryone()
        reloadBots()
        refreshHome()
    }

    private fun saveRemoteAccess() {
        bridge.setRemoteAccess(remoteAccessBox.isSelected, startWithWindowsBox.isSelected)
        relayStatus.text = bridge.remoteStatus().indicator
        refreshHome()
    }

    private fun applyRelaySettings() {
        if (relayThisPc.isSelected) {
            moveHeartHere()
            return
        }
        val result = bridge.setCustomRelay(relayUrlField.text, String(relayPinField.password))
        relayStatus.text = when (result) {
            is RelayResult.Ok -> "Using the custom connection."
            is RelayResult.Error -> result.message
        }
    }

    private fun moveHeartHere() {
        val result = bridge.moveHeartHere()
        relayStatus.text = when (result) {
            is RelayResult.Ok -> "This PC is handling connections."
            is RelayResult.Error -> result.message
        }
        relayThisPc.isSelected = true
        refreshHome()
    }

    private fun clearLog() {
        bridge.clearActivity()
        reloadLog()
    }

    private fun tick() {
        val offer = currentOffer
        if (offer != null) {
            val remaining = ((offer.expiresAtMillis - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            countdownLabel.text = if (remaining > 0) {
                "Expires in ${remaining / 60}:${"%02d".format(remaining % 60)}"
            } else {
                "Expired"
            }
            if (remaining == 0L) {
                currentOffer = null
                pairingMessage.text = "This invite expired. Creating a new one…"
                if (frame.isVisible) newOffer()
            }
        }
        refreshHome()
        maybeShowApproval()
        if (logArea.isShowing) reloadLog()
    }

    private fun refreshHome() {
        refreshSnapshot(bridge.snapshot())
        relayStatus.text = bridge.remoteStatus().detail
    }

    private fun maybeShowApproval() {
        val pending = bridge.pendingApprovals()
        val liveKeys = pending.map { approvalKey(it) }.toSet()
        shownApprovals.retainAll(liveKeys)
        val next = pending.firstOrNull { approvalKey(it) !in shownApprovals } ?: return
        presentApproval(next)
    }

    private fun presentApproval(pending: PendingApproval) {
        val key = approvalKey(pending)
        if (key in shownApprovals && approvalDialog?.isVisible == true) return
        shownApprovals.add(key)
        approvalDialog?.dispose()
        val dialog = ApprovalDialog(
            owner = frame,
            pending = pending,
            onAllow = { level ->
                if (bridge.approve(pending, level)) {
                    pairingMessage.text = "${pending.botName} is connected."
                }
                shownApprovals.remove(key)
                refreshHome()
            },
            onDeny = {
                bridge.deny(pending)
                pairingMessage.text = "Denied ${pending.botName}."
                shownApprovals.remove(key)
                refreshHome()
            },
        )
        approvalDialog = dialog
        dialog.showFront()
    }

    private fun reloadBots() {
        val live = bridge.bots()
        val snapshot = bridge.snapshot()
        botsPanel.removeAll()
        if (live.isEmpty()) {
            botsPanel.add(JLabel("No bots connected yet."))
        } else {
            for (bot in live) {
                botsPanel.add(botRow(bot, snapshot.connectedBots.contains(bot.botId)))
                botsPanel.add(Box.createVerticalStrut(6))
            }
        }
        botsPanel.revalidate()
        botsPanel.repaint()
    }

    private fun botRow(bot: BotRecord, connected: Boolean): JComponent {
        val row = JPanel(BorderLayout(8, 0))
        row.border = BorderFactory.createEmptyBorder(6, 8, 6, 8)
        val state = when {
            !bot.enabled -> "Off"
            connected -> "Connected"
            else -> "Paired"
        }
        val label = JLabel("${bot.name}  ·  ${PermissionCopy.label(bot.level)}  ·  $state")
        val buttons = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0))
        buttons.add(JButton(if (bot.enabled) "Turn off" else "Turn on").apply {
            addActionListener {
                bridge.setEnabled(bot.botId, !bot.enabled)
                reloadBots()
            }
        })
        buttons.add(JButton("Disconnect").apply {
            addActionListener {
                bridge.setEnabled(bot.botId, false)
                reloadBots()
            }
        })
        buttons.add(JButton("Remove").apply {
            addActionListener {
                val answer = JOptionPane.showConfirmDialog(
                    frame,
                    "Remove ${bot.name}? It will need a new invite to connect again.",
                    "Remove bot",
                    JOptionPane.OK_CANCEL_OPTION,
                )
                if (answer == JOptionPane.OK_OPTION) {
                    bridge.unpair(bot.botId)
                    reloadBots()
                }
            }
        })
        row.add(label, BorderLayout.CENTER)
        row.add(buttons, BorderLayout.EAST)
        return row
    }

    private fun reloadLog() {
        val entries = bridge.activityEntries(300, null)
        logArea.text = if (entries.isEmpty()) "No activity yet." else entries.joinToString("\n") { it.line() }
        logArea.caretPosition = 0
    }

    private fun plainStatus(snapshot: DesktopSnapshot): String {
        val pending = bridge.pendingApprovals()
        return when {
            pending.isNotEmpty() -> "Waiting for your approval"
            snapshot.controllerName != null -> "${snapshot.controllerName} is controlling this PC"
            snapshot.relayConnected -> "Ready for bots"
            else -> "Starting…"
        }
    }

    private fun paintBanner(snapshot: DesktopSnapshot) {
        val pending = bridge.pendingApprovals().isNotEmpty()
        val (bg, fg) = when {
            pending -> Color(0xFF, 0xF3, 0xCD) to Color(0x6B, 0x4F, 0x00)
            snapshot.controller != null -> Color(0xD6, 0xEA, 0xFF) to Color(0x0B, 0x3D, 0x91)
            snapshot.relayConnected -> Color(0xD9, 0xF2, 0xE3) to Color(0x1B, 0x5E, 0x20)
            else -> Color(0xEE, 0xEE, 0xEE) to Color(0x33, 0x33, 0x33)
        }
        statusBanner.background = bg
        statusBanner.foreground = fg
    }

    private fun approvalKey(pending: PendingApproval): String = pending.botId + ":" + pending.botFingerprint

    private companion object {
        const val HOME = "home"
        const val CONNECT = "connect"
        const val ACTIVITY = "activity"
        const val SETTINGS = "settings"
    }
}
