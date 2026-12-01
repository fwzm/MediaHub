package com.mediahub.core.common

import com.mediahub.model.PlaybackSourceOption
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-local handoff from the detail source resolver to the player.
 *
 * ADR-038 keeps canonical occurrences out of navigation arguments, so the detail page
 * publishes the already-resolved playable lines here. The player reads the aggregate for
 * its own serverId/itemId. Because a line switch navigates to another copy's route, the
 * same Snapshot is also registered under every playable copy's key, so the new player can
 * still see the full aggregate and switch back. A later publish for a copy replaces that
 * copy's key with its own aggregate. This is intentionally memory-only; after process
 * death the player simply starts with a single (current) source.
 */
object PlayerSourceHandoff {
    private const val MAX_OPTIONS = 64

    data class Snapshot(
        val serverId: String,
        val itemId: String,
        val options: List<PlaybackSourceOption>,
        val truncated: Boolean,
    )

    private val entries = ConcurrentHashMap<String, Snapshot>()

    fun publish(
        serverId: String,
        itemId: String,
        options: List<PlaybackSourceOption>,
        truncated: Boolean = false,
    ) {
        val limited = if (options.size > MAX_OPTIONS) options.take(MAX_OPTIONS) else options
        val snapshot = Snapshot(
            serverId = serverId,
            itemId = itemId,
            options = limited,
            truncated = truncated || options.size > MAX_OPTIONS,
        )
        // The aggregate serves every playable copy: after switching to another server's
        // line the player must still find the full list (and be able to switch back).
        // Every alias points at this one Snapshot, so clearing it clears all aliases.
        entries.filterValues { it.serverId == serverId && it.itemId == itemId }
            .keys.forEach { entries.remove(it) }
        entries[key(serverId, itemId)] = snapshot
        snapshot.options.forEach { entries[key(it.serverId, it.itemId)] = snapshot }
    }

    fun snapshotFor(serverId: String, itemId: String): Snapshot? = entries[key(serverId, itemId)]

    fun clearFor(serverId: String, itemId: String) {
        val removed = entries.remove(key(serverId, itemId)) ?: return
        entries.filterValues { it === removed }.keys.forEach { entries.remove(it) }
    }

    private fun key(serverId: String, itemId: String): String = serverId + "\u0000" + itemId
}
