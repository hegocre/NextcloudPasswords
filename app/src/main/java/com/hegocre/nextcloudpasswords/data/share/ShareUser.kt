package com.hegocre.nextcloudpasswords.data.share

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable

/**
 * Data class representing a user member of a password share.
 *
 * @property id The id of the user.
 * @property name The display name of the user.
 */
@Parcelize
@Serializable
data class ShareUser(
    val id: String,
    val name: String
) : Parcelable

