package dev.phonebridge.app

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import dev.phonebridge.executor.UiTreeSnapshot

/** Developer diagnostics that used to sit on the home screen. */
class DiagnosticsActivity : Activity() {
    private lateinit var testResult: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_diagnostics)
        testResult = findViewById(R.id.test_result)
        findViewById<Button>(R.id.test_screen_read).setOnClickListener { showScreenReadResult() }
    }

    private fun showScreenReadResult() {
        if (!AccessibilityBridge.isConnected) {
            testResult.setText(R.string.main_test_result_disabled)
            return
        }
        val tree = AccessibilityBridge.service?.readTree()
        if (tree == null) {
            testResult.setText(R.string.main_test_result_disabled)
            return
        }
        val snapshot = UiTreeSnapshot.capture(tree)
        val lines = buildList {
            add("nodes: ${snapshot.size}")
            add("root: ${snapshot.root?.node?.className ?: "none"}")
            snapshot.nodes()
                .filter { it.node.clickable || it.node.editable }
                .take(12)
                .forEach { indexed ->
                    val label = indexed.node.text ?: indexed.node.contentDescription ?: indexed.node.className
                    add("${indexed.id}  ${if (indexed.node.editable) "editable" else "clickable"}  $label")
                }
        }
        testResult.text = lines.joinToString("\n")
    }
}
