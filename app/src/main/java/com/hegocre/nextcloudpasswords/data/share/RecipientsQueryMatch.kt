package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

@Serializable
data class RecipientsQueryMatch(
    val id: String,
    val name: String,
    val type: String,
    val context: String
)
