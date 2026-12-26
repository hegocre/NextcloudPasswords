package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

@Serializable
data class UpdatedShare(
    val id: String,
    val expires: Int? = null,
    val editable: Boolean = false,
    val shareable: Boolean = false
)
