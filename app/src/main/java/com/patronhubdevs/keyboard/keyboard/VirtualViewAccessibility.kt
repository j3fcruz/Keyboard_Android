package com.patronhubdevs.keyboard.keyboard

import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import android.widget.Button

/**
 * Exposes the items a custom-drawn view paints (keys, suggestion slots, toolbar buttons) as
 * virtual accessibility nodes, so TalkBack, Switch Access and other services can find,
 * announce and activate them. Framework APIs only (no extra dependency).
 *
 * With [liftToType] set, lifting the finger during touch exploration activates the item
 * under it, as on other Android keyboards; a double-tap activates the focused item.
 */
class VirtualViewAccessibility(
    private val host: View,
    private val items: Items,
    private val liftToType: Boolean,
) : AccessibilityNodeProvider() {

    interface Items {
        fun count(): Int
        fun bounds(id: Int, out: Rect)
        fun label(id: Int): CharSequence
        /** Item under the point (view coordinates), or -1. */
        fun at(x: Float, y: Float): Int
        fun activate(id: Int)
    }

    private val manager = host.context.getSystemService(AccessibilityManager::class.java)
    private var focused = NONE
    private var hovered = NONE
    private val rect = Rect()
    private val location = IntArray(2)

    private val enabled: Boolean get() = manager?.isEnabled == true
    private val exploring: Boolean get() = enabled && manager?.isTouchExplorationEnabled == true

    override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
        if (virtualViewId == HOST_VIEW_ID) {
            @Suppress("DEPRECATION")
            val info = AccessibilityNodeInfo.obtain(host)
            host.onInitializeAccessibilityNodeInfo(info)
            for (i in 0 until items.count()) info.addChild(host, i)
            return info
        }
        if (virtualViewId !in 0 until items.count()) return null
        @Suppress("DEPRECATION")
        val info = AccessibilityNodeInfo.obtain(host, virtualViewId)
        info.packageName = host.context.packageName
        info.className = Button::class.java.name
        info.setParent(host)
        items.bounds(virtualViewId, rect)
        @Suppress("DEPRECATION")
        info.setBoundsInParent(rect)
        host.getLocationOnScreen(location)
        rect.offset(location[0], location[1])
        info.setBoundsInScreen(rect)
        info.contentDescription = items.label(virtualViewId)
        info.isEnabled = true
        info.isClickable = true
        info.isVisibleToUser = true
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
        if (focused == virtualViewId) {
            info.isAccessibilityFocused = true
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS)
        } else {
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS)
        }
        return info
    }

    override fun performAction(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
        if (virtualViewId == HOST_VIEW_ID) return host.performAccessibilityAction(action, arguments)
        if (virtualViewId !in 0 until items.count()) return false
        return when (action) {
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                if (focused != virtualViewId) {
                    focused = virtualViewId
                    host.invalidate()
                    send(virtualViewId, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
                }
                true
            }
            AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> {
                if (focused == virtualViewId) {
                    focused = NONE
                    host.invalidate()
                    send(virtualViewId, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED)
                }
                true
            }
            AccessibilityNodeInfo.ACTION_CLICK -> {
                items.activate(virtualViewId)
                send(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
                true
            }
            else -> false
        }
    }

    /** Call from the host's dispatchHoverEvent. Returns true when handled. */
    fun onHover(event: MotionEvent): Boolean {
        if (!exploring) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> setHovered(items.at(event.x, event.y))
            MotionEvent.ACTION_HOVER_EXIT -> {
                val id = hovered
                val inside = event.x >= 0f && event.y >= 0f && event.x < host.width && event.y < host.height
                setHovered(NONE)
                if (liftToType && inside && id != NONE && items.at(event.x, event.y) == id) {
                    items.activate(id)
                    send(id, AccessibilityEvent.TYPE_VIEW_CLICKED)
                }
            }
            else -> return false
        }
        return true
    }

    private fun setHovered(id: Int) {
        if (id == hovered) return
        val old = hovered
        hovered = id
        if (old != NONE) send(old, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
        if (id != NONE) send(id, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
    }

    /** Call whenever the set of items or their labels change (new layout, shift state, ...). */
    fun onItemsChanged() {
        focused = NONE
        hovered = NONE
        if (enabled) host.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    }

    private fun send(id: Int, type: Int) {
        if (!enabled) return
        val parent = host.parent ?: return
        @Suppress("DEPRECATION")
        val event = AccessibilityEvent.obtain(type)
        event.packageName = host.context.packageName
        event.className = Button::class.java.name
        event.contentDescription = items.label(id)
        event.setSource(host, id)
        parent.requestSendAccessibilityEvent(host, event)
    }

    companion object {
        private const val NONE = -1
    }
}
