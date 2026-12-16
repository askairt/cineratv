package com.lagradost.cloudstream3.ui.settings.extensions

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Host-compatibility class: extensions (e.g. MegaProvider) reference this exact
 * class when they add repositories. Keep the shape identical to CloudStream's.
 */
@Serializable
data class RepositoryData(
    @SerialName("iconUrl") val iconUrl: String? = null,
    @SerialName("name") val name: String = "",
    @SerialName("url") val url: String = "",
    @SerialName("description") val description: String? = null,
) {
    constructor(name: String, url: String) : this(
        iconUrl = null,
        name = name,
        url = url,
        description = null
    )

    constructor(iconUrl: String?, name: String, url: String) : this(
        iconUrl = iconUrl,
        name = name,
        url = url,
        description = null
    )
}