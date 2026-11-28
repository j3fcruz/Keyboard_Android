package com.patronhubdevs.keyboard.clipboard

/**
 * Clips the user chose to keep, most recent first. Held in memory only: nothing is written
 * to disk and the list is gone when the keyboard process ends. Items are added solely by an
 * explicit user action in the clipboard panel.
 */
class ClipboardHistory(private val capacity: Int = 20) {
    private val items = ArrayList<String>()

    @Synchronized fun add(text: String) {
        val clean = text.take(MAX_ITEM_LENGTH)
        if (clean.isBlank()) return
        items.remove(clean)
        items.add(0, clean)
        while (items.size > capacity) items.removeAt(items.size - 1)
    }

    @Synchronized fun remove(text: String) { items.remove(text) }

    @Synchronized fun clear() { items.clear() }

    @Synchronized fun contains(text: String): Boolean = items.contains(text.take(MAX_ITEM_LENGTH))

    @Synchronized fun snapshot(): List<String> = ArrayList(items)

    companion object {
        const val MAX_ITEM_LENGTH = 10_000
    }
}
