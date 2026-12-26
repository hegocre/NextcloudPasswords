package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

@Serializable
data class RecipientsQuery(
    val search: String,
    val limit: Int = 5,
    val withGroups: Boolean = true
)
