package dev.phonebridge.desktop.ui

import java.awt.Component
import java.awt.Container
import java.awt.Rectangle
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Headless check that the Connect a bot card shows Copy invite and the QR at the default size.
 */
class PairingTabLayoutTest {
    private fun build(): Container {
        val views = ConnectBotLayout.Views(
            qrLabel = JLabel(),
            countdownLabel = JLabel("Expires in 10:00"),
            messageLabel = JLabel(" "),
            codeLabel = JLabel("7K4-Q9B"),
            morePanel = JPanel(),
            remoteLabel = JLabel("Remote access: on"),
        )
        val actions = ConnectBotLayout.Actions({}, {}, {}, {}, {})
        return ConnectBotLayout.build(views, actions) as Container
    }

    private fun layoutAll(component: Component) {
        if (component is Container) {
            component.doLayout()
            component.components.forEach(::layoutAll)
        }
    }

    private fun find(root: Container, predicate: (Component) -> Boolean): List<Component> {
        val out = mutableListOf<Component>()
        fun walk(c: Component) {
            if (predicate(c)) out += c
            if (c is Container) c.components.forEach(::walk)
        }
        walk(root)
        return out
    }

    private fun visibleBounds(root: Container, c: Component): Rectangle {
        var rect = Rectangle(0, 0, c.width, c.height)
        var node: Component = c
        while (node !== root) {
            val parent = node.parent ?: return Rectangle()
            rect.translate(node.x, node.y)
            rect = rect.intersection(Rectangle(0, 0, parent.width, parent.height))
            node = parent
        }
        return rect
    }

    private fun assertCopyVisible(width: Int, height: Int) {
        val root = build()
        root.setSize(width, height)
        layoutAll(root)
        val button = find(root) { it is JButton && it.text == ConnectBotLayout.COPY_INVITE }.single()
        val visible = visibleBounds(root, button)
        assertTrue(
            visible.width > 0 && visible.height > 0 && button.height > 0,
            "'${ConnectBotLayout.COPY_INVITE}' should be visible at ${width}x$height, but its visible area was $visible",
        )
        val qr = find(root) { it is JLabel && it.preferredSize.width == ConnectBotLayout.QR_SIZE }.single()
        assertTrue(visibleBounds(root, qr).height > 0, "the QR should be visible at ${width}x$height")
    }

    @Test fun everythingShowsAtTheDefaultWindowSize() = assertCopyVisible(830, 520)

    @Test fun everythingShowsAtTheReportedLiveSize() = assertCopyVisible(814, 500)

    @Test fun everythingShowsAtTheMinimumWindowSize() {
        val root = build()
        root.setSize(670, 400)
        layoutAll(root)
        val center = find(root) { it.name == ConnectBotLayout.CENTER_NAME }.single()
        assertTrue(center.height >= 80, "the connect card keeps a usable height, got ${center.height}")
        val button = find(root) { it is JButton && it.text == ConnectBotLayout.COPY_INVITE }.single()
        assertTrue(button.height > 0, "Copy invite stays on the card")
    }
}
