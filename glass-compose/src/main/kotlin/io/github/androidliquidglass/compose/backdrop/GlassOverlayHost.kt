package io.github.androidliquidglass.compose.backdrop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState

/** Entry hosted inside GlassBackdrop's in-window overlay layer. */
@Immutable
internal class GlassOverlayEntry(
    val key: Any,
    val content: @Composable () -> Unit,
)

/**
 * In-window overlay registry owned by [GlassBackdrop].
 *
 * Unlike `Popup` or `Dialog` (which attach separate Views/windows on Android and cannot sample the
 * app's RenderNode backdrop), entries here draw in the same window and composition tree above all
 * other foreground content, so they sample `GlassBackdrop` with true refraction.
 */
class GlassOverlayHost internal constructor() {
    private val _entries = mutableStateListOf<GlassOverlayEntry>()
    internal val entries: List<GlassOverlayEntry> get() = _entries

    fun put(key: Any, content: @Composable () -> Unit) {
        val index = _entries.indexOfFirst { it.key == key }
        if (index >= 0) {
            _entries[index] = GlassOverlayEntry(key, content)
        } else {
            _entries.add(GlassOverlayEntry(key, content))
        }
    }

    fun remove(key: Any) {
        val index = _entries.indexOfFirst { it.key == key }
        if (index >= 0) {
            _entries.removeAt(index)
        }
    }
}

internal val LocalGlassOverlayHost = compositionLocalOf<GlassOverlayHost?> { null }

/**
 * Registers [content] in [GlassBackdrop]'s overlay host while [visible] is true.
 * Requires a `GlassBackdrop` ancestor (callers validate via `requireGlassBackdropState`).
 */
@Composable
internal fun HostInGlassOverlay(
    visible: Boolean,
    key: Any,
    content: @Composable () -> Unit,
) {
    val host = LocalGlassOverlayHost.current
    if (host != null && visible) {
        val currentContent = rememberUpdatedState(content)
        DisposableEffect(host, key) {
            host.put(key) { currentContent.value() }
            onDispose { host.remove(key) }
        }
    }
}

@Composable
internal fun RenderGlassOverlays(host: GlassOverlayHost) {
    host.entries.forEach { entry ->
        key(entry.key) { entry.content() }
    }
}
