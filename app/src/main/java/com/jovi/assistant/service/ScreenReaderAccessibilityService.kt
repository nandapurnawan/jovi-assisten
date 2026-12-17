package com.jovi.assistant.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

class ScreenReaderAccessibilityService : AccessibilityService() {

    companion object {
        private var instanceRef: WeakReference<ScreenReaderAccessibilityService>? = null

        private val _isServiceActive = MutableStateFlow(false)
        val isServiceActive: StateFlow<Boolean> = _isServiceActive.asStateFlow()

        private val _latestScreenText = MutableStateFlow("")
        val latestScreenText: StateFlow<String> = _latestScreenText.asStateFlow()

        private val _activePackageName = MutableStateFlow("")
        val activePackageName: StateFlow<String> = _activePackageName.asStateFlow()

        fun isAccessibilityEnabled(context: Context): Boolean {
            val expectedComponent = ComponentName(
                context,
                ScreenReaderAccessibilityService::class.java
            ).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':').any {
                it.equals(expectedComponent, ignoreCase = true)
            }
        }

        /**
         * Memicu pembacaan ulang seluruh node teks di jendela aktif saat ini.
         */
        fun captureNow(): String? {
            val service = instanceRef?.get() ?: return null
            val captured = service.extractActiveScreenText()
            if (captured.isNotBlank()) {
                _latestScreenText.value = captured
            }
            return captured.ifBlank { null }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isServiceActive.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        // Jangan menimpa cache konteks layar dengan UI overlay Jovi sendiri
        if (pkg == packageName) return

        if (pkg.isNotBlank()) {
            _activePackageName.value = pkg
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            val extracted = extractActiveScreenText()
            if (extracted.isNotBlank()) {
                _latestScreenText.value = extracted
            }
        }
    }

    override fun onInterrupt() {
        _isServiceActive.value = false
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _isServiceActive.value = false
        instanceRef?.clear()
        instanceRef = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        _isServiceActive.value = false
        instanceRef?.clear()
        instanceRef = null
        super.onDestroy()
    }

    fun extractActiveScreenText(): String {
        val collectedLines = LinkedHashSet<String>()
        val rootNodes = mutableListOf<AccessibilityNodeInfo>()

        rootInActiveWindow?.let { rootNodes.add(it) }
        runCatching {
            windows?.forEach { window ->
                val winRoot = window.root
                if (winRoot != null && winRoot.packageName?.toString() != packageName) {
                    rootNodes.add(winRoot)
                }
            }
        }

        val visited = HashSet<Int>()
        for (root in rootNodes) {
            if (root.packageName?.toString() == packageName) continue
            traverseNode(
                node = root,
                depth = 0,
                visited = visited,
                output = collectedLines
            )
        }

        return collectedLines.joinToString(separator = "\n").take(6000)
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo?,
        depth: Int,
        visited: MutableSet<Int>,
        output: MutableSet<String>
    ) {
        if (node == null || depth > 28) return
        val identity = System.identityHashCode(node)
        if (!visited.add(identity)) return
        if (!node.isVisibleToUser) return

        // Lindungi privasi: jangan pernah membaca kolom kata sandi
        if (node.isPassword) return

        val nodeText = node.text?.toString()?.trim().orEmpty()
        val contentDesc = node.contentDescription?.toString()?.trim().orEmpty()

        if (nodeText.length >= 2) {
            output.add(nodeText)
        } else if (contentDesc.length >= 3 && !contentDesc.startsWith("Navigate", ignoreCase = true)) {
            output.add(contentDesc)
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            traverseNode(
                node = child,
                depth = depth + 1,
                visited = visited,
                output = output
            )
        }
    }
}