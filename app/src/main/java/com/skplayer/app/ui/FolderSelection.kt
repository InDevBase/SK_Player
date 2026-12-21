package com.skplayer.app.ui

/**
 * Pure selection rules for the Home folder list.
 *
 * Long-press selects/deselects a folder instead of hiding it immediately; hiding is only performed
 * by the explicit "Hide folder" menu action or the contextual "Hide" action in selection mode.
 */
object FolderSelection {
    fun toggle(selected: Set<String>, key: String): Set<String> =
        if (key in selected) selected - key else selected + key

    fun clear(): Set<String> = emptySet()
}
