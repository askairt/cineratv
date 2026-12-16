package com.lagradost.cloudstream3.utils

import android.content.Context
import androidx.annotation.StringRes

/** Host-compatibility of CloudStream's UiText. */
sealed class UiText {
    data class DynamicString(val value: String) : UiText()

    class StringResource(
        @StringRes val resId: Int,
        val args: List<Any> = emptyList()
    ) : UiText()

    fun asString(context: Context): String = when (this) {
        is DynamicString -> value
        is StringResource -> context.getString(resId)
    }
}

fun txt(value: String): UiText = UiText.DynamicString(value)