package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

/**
 * Data class representing an Updated Share and containing all its required information.
 *
 * @property id The UUID of the share.
 * @property expires Unix timestamp when the share will expire.
 * @property editable Whether or not the receiving user can edit the password.
 * @property shareable Whether or not the receiving user can share the password again.
 */
@Serializable
data class UpdatedShare(
    val id: String,
    val expires: Long? = null,
    val editable: Boolean = false,
    val shareable: Boolean = false
)
