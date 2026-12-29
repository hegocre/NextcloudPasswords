package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

/**
 * Data class representing a Deleted Share and containing all its required information.
 *
 * @property id The UUID of the share.
 */
@Serializable
data class DeletedShare(
    val id: String
)