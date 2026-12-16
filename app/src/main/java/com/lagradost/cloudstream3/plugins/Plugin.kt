package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources

/**
 * Host-compatibility base class. Every extension's plugin class extends this.
 * Mirrors CloudStream's `Plugin` (minus the external-player action hooks).
 */
abstract class Plugin : BasePlugin() {

    /** Called when the plugin is loaded. */
    open fun load(context: Context) {
        load()
    }

    /** Resources, present only when the extension declares `requiresResources`. */
    var resources: Resources? = null

    /** Optional custom settings screen hook, set by some extensions. */
    var openSettings: ((context: Context) -> Unit)? = null
}