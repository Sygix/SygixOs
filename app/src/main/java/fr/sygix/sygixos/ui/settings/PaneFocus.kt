/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import fr.sygix.sygixos.domain.HiddenPaneLayout

data class PaneRefocus(val key: String, val request: Long)

class PaneFocus {
    var focused: String? = null
        private set
    private var focusedIndex = 0
    private var asked: String? = null
    private var shownOrder = emptyList<String>()
    private var shownVisit = -1L
    private var shownReturn: Long? = null
    private var current: PaneRefocus? = null
    private var requests = 0L

    fun onFocused(key: String) {
        focusedIndex = shownOrder.indexOf(key)
        focused = key.takeIf { focusedIndex >= 0 }
        asked = null
    }

    fun ask(key: String) { asked = key }

    fun clear() {
        focused = null
        asked = null
    }

    fun follow(order: List<String>, visit: Long, returned: Long = 0, free: Boolean = true): PaneRefocus? {
        if (shownReturn != null && shownReturn != returned) asked = order.firstOrNull()
        shownReturn = returned
        val target = if (visit == shownVisit) target(order, free) else null
        if (target != null) {
            focused = target
            focusedIndex = order.indexOf(target)
            current = PaneRefocus(target, ++requests)
        } else if (visit != shownVisit) {
            current = null
        }
        shownVisit = visit
        shownOrder = order
        return current
    }

    private fun target(order: List<String>, free: Boolean): String? {
        val key = asked?.takeIf { free && it in order }
        if (key != null) asked = null
        return key ?: if (order != shownOrder) HiddenPaneLayout.refocus(order, focused, focusedIndex) else null
    }
}
