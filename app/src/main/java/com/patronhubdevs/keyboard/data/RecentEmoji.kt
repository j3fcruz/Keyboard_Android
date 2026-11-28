package com.patronhubdevs.keyboard.data

/**
 * Most recently used emoji, newest first. Reads and writes go through [persist] and
 * [preload], which the app runs off the main thread; tapping an emoji only touches memory.
 */
class RecentEmoji(
    private val store: TextFileStore,
    private val persist: (write: () -> Unit) -> Unit,
    private val max: Int = 32,
) {
    private val items = ArrayList<String>()
    private var loaded = false

    /** Loads the stored list; call once from a background thread. */
    fun preload() = synchronized(this) { ensure() }

    @Synchronized fun list(): List<String> { ensure(); return ArrayList(items) }

    fun use(emoji: String) {
        synchronized(this) {
            ensure()
            items.remove(emoji)
            items.add(0, emoji)
            while (items.size > max) items.removeAt(items.size - 1)
        }
        persist { store.write(snapshot()) }
    }

    @Synchronized private fun snapshot(): String = items.joinToString("\n")

    fun clear() {
        synchronized(this) { items.clear(); loaded = true }
        persist { store.delete() }
    }

    private fun ensure() {
        if (loaded) return
        loaded = true
        items.addAll(store.read().lines().filter { it.isNotBlank() }.take(max))
    }
}
