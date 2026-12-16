package com.lagradost.cloudstream3.syncproviders

import com.lagradost.cloudstream3.utils.UiText

/** Host-compatibility interface for sync providers (AniList, MAL, ...). */
interface SyncAPI {
    val name: UiText

    fun getAllLibraryLists(): List<LibraryList>

    fun getItems(): List<Any?> = emptyList()

    class LibraryList {
        val name: UiText = UiText.DynamicString("")
        fun getItems(): List<Any?> = emptyList()
    }

    class LibraryMetadata {
        fun getAllLibraryLists(): List<LibraryList> = emptyList()
    }
}