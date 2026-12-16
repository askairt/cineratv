package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.utils.Event

/**
 * Host-compatibility stub. Some extensions subscribe to
 * `MainActivity.Companion.afterPluginsLoadedEvent`.
 */
class MainActivity {
    companion object {
        val afterPluginsLoadedEvent = Event<Boolean>()
    }
}