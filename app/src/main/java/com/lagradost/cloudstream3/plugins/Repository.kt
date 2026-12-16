package com.lagradost.cloudstream3.plugins

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Repository manifest (repo.json). Shape compatible with CloudStream. */
@Serializable
data class Repository(
    @SerialName("iconUrl") val iconUrl: String? = null,
    @SerialName("name") val name: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("manifestVersion") val manifestVersion: Int = 1,
    @SerialName("pluginLists") val pluginLists: List<String> = emptyList(),
)

/** One entry in a plugins.json list. */
@Serializable
data class SitePlugin(
    @SerialName("url") val url: String = "",
    @SerialName("status") val status: Int = 1,
    @SerialName("version") val version: Int = 0,
    @SerialName("apiVersion") val apiVersion: Int = 1,
    @SerialName("name") val name: String = "",
    @SerialName("internalName") val internalName: String = "",
    @SerialName("authors") val authors: List<String> = emptyList(),
    @SerialName("description") val description: String? = null,
    @SerialName("repositoryUrl") val repositoryUrl: String? = null,
    @SerialName("tvTypes") val tvTypes: List<String>? = null,
    @SerialName("language") val language: String? = null,
    @SerialName("iconUrl") val iconUrl: String? = null,
    @SerialName("fileSize") val fileSize: Long? = null,
    @SerialName("fileHash") val fileHash: String? = null,
)

/** Runtime record of an installed plugin. */
data class PluginData(
    val internalName: String,
    val url: String?,
    val isOnline: Boolean,
    val filePath: String,
    val version: Int,
)