package com.lagradost.cloudstream3.utils

import android.content.Context
import android.content.SharedPreferences

/** Host-compatibility shim for extension key/value storage. */
object DataStore {
    private const val PREFERENCES_NAME = "bitstream_datastore"

    fun getFolderName(folder: String, path: String): String = "$folder/$path"

    fun getSharedPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
}