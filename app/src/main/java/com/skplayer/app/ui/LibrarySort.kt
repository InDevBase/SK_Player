package com.skplayer.app.ui

import android.content.Context
import com.skplayer.app.data.VideoItem
import androidx.core.content.edit

/**
 * Practical sort orders for the library (P3-025). Applied to folder contents
 * and search results so both views always agree.
 */
enum class LibrarySort(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    NAME("Name A-Z"),
    LARGEST("Largest first"),
    LONGEST("Longest first");

    fun next(): LibrarySort = entries[(ordinal + 1) % entries.size]
}

fun sortVideos(videos: List<VideoItem>, sort: LibrarySort): List<VideoItem> = when (sort) {
    LibrarySort.NEWEST -> videos.sortedWith(
        compareByDescending<VideoItem> { it.dateAddedMs }.thenBy { it.name.lowercase() }
    )
    LibrarySort.OLDEST -> videos.sortedWith(
        compareBy<VideoItem> { it.dateAddedMs }.thenBy { it.name.lowercase() }
    )
    LibrarySort.NAME -> videos.sortedBy { it.name.lowercase() }
    LibrarySort.LARGEST -> videos.sortedByDescending { it.sizeBytes }
    LibrarySort.LONGEST -> videos.sortedByDescending { it.durationMs }
}

private const val SORT_PREFS = "skplayer_library"
private const val SORT_KEY = "library_sort"

fun loadSortMode(context: Context): LibrarySort {
    val stored = context.getSharedPreferences(SORT_PREFS, Context.MODE_PRIVATE)
        .getString(SORT_KEY, null)
    return LibrarySort.entries.firstOrNull { it.name == stored } ?: LibrarySort.NEWEST
}

fun saveSortMode(context: Context, sort: LibrarySort) {
    context.getSharedPreferences(SORT_PREFS, Context.MODE_PRIVATE).edit {
        putString(SORT_KEY, sort.name)
    }
}
