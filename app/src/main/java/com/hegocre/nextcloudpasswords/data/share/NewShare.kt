package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

/**
 * Data class representing a New Share and containing all its required information.
 *
 * @property password The UUID of the password.
 * @property receiver The user id of the user which the password should be shared with.
 * @property type The type of the share.
 * @property expires Unix timestamp when the share will expire.
 * @property editable Whether or not the receiving user can edit the password.
 * @property shareable Whether or not the receiving user can share the password again.
 */
@Serializable
data class NewShare(
    val password: String,
    val receiver: String,
    val type: String = "user",
    val expires: Long? = null,
    val editable: Boolean = false,
    val shareable: Boolean = false
)
