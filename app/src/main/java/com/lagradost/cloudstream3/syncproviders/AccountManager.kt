package com.lagradost.cloudstream3.syncproviders

import com.lagradost.cloudstream3.syncproviders.providers.AniListApi

/** Host-compatibility holder for sync APIs. */
class AccountManager {
    companion object {
        val aniListApi: AniListApi by lazy { AniListApi() }
    }
}