package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

@Serializable
data class NewShare(
    val password: String,
    val receiver: String,
    val type: String = "user",
    val expires: Int? = null,
    val editable: Boolean = false,
    val shareable: Boolean = false
)
