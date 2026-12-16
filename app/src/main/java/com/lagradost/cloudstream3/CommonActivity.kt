package com.lagradost.cloudstream3

import android.app.Activity

/** Host-compatibility holder for the current foreground activity. */
object CommonActivity {
    @Volatile
    var activity: Activity? = null
}