package com.lagradost.cloudstream3.syncproviders

/** Host-compatibility wrapper around a [SyncAPI]. */
class SyncRepo(private val api: SyncAPI) {
    fun authUser(): AuthUser? = null
}