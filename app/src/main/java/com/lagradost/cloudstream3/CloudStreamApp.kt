package com.lagradost.cloudstream3

import android.content.Context
import android.content.SharedPreferences

/**
 * Host-compatibility shim for extensions that persist key/value data via
 * `CloudStreamApp`. Backed by SharedPreferences.
 */
class CloudStreamApp {
    companion object {
        @Volatile
        var context: Context? = null
            private set

        fun init(ctx: Context) {
            context = ctx.applicationContext
            // Extensions and the WebView resolver read the Android context through
            // com.lagradost.api.getContext(). The library only declares setContext,
            // so without this call getContext() returns null and every WebView based
            // extractor fails.
            com.lagradost.api.setContext(ctx.applicationContext)
        }

        private fun prefs(folder: String): SharedPreferences? =
            context?.getSharedPreferences("bitstream_$folder", Context.MODE_PRIVATE)

        fun <T> setKey(folder: String, path: String, value: T) {
            // Store primitives with their own type. Writing everything as a String
            // made typed reads from extensions throw ClassCastException, because
            // SharedPreferences checks the stored type.
            val editor = prefs(folder)?.edit() ?: return
            when (value) {
                is Boolean -> editor.putBoolean(path, value)
                is Int -> editor.putInt(path, value)
                is Long -> editor.putLong(path, value)
                is Float -> editor.putFloat(path, value)
                is String -> editor.putString(path, value)
                else -> editor.putString(path, value?.toString())
            }
            editor.apply()
        }

        fun <T> setKey(path: String, value: T) = setKey("default", path, value)

        fun removeKey(path: String) {
            prefs("default")?.edit()?.remove(path)?.apply()
        }

        fun <T : Any> getKey(path: String, valueType: Class<T>): T? {
            val store = prefs("default") ?: return null
            return runCatching {
                when (valueType) {
                    Boolean::class.javaObjectType -> store.getBoolean(path, false)
                    Int::class.javaObjectType -> store.getInt(path, 0)
                    Long::class.javaObjectType -> store.getLong(path, 0L)
                    Float::class.javaObjectType -> store.getFloat(path, 0f)
                    String::class.java -> store.getString(path, null)
                    else -> store.getString(path, null)
                }
            }.getOrNull() as? T
        }
    }
}