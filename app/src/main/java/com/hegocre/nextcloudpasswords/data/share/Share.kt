package com.hegocre.nextcloudpasswords.data.share

import android.os.Parcelable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable

/**
 * Data class representing a
 * [Share Object](https://git.mdns.eu/nextcloud-passwords/passwords/-/wikis/Developers/Api/Share-API/The-Share-Object)
 * and containing all of its information.
 *
 * @property id The UUID of the share.
 * @property created Unix timestamp when the share was created.
 * @property updated Unix timestamp when the share was updated.
 * @property expires Unix timestamp when the share will expire.
 * @property editable Whether or not the receiving user can edit the password.
 * @property shareable Whether or not the receiving user can share the password again.
 * @property updatePending Whether or not data changes for this share are in queue.
 * @property password The UUID of the password.
 * @property owner Object with the id and the full name of the owner.
 * @property receiver Object with the id and the full name of the receiver.
 */
@Parcelize
@Serializable
@Entity(tableName = "shares", indices = [Index(value = ["id"], unique = true)])
data class Share(
    @PrimaryKey
    val id: String,
    val created: Int,
    val updated: Int,
    val expires: Long?,
    val editable: Boolean,
    val shareable: Boolean,
    val updatePending: Boolean,
    val password: String,
    val owner: ShareUser,
    val receiver: ShareUser,
    val client: String
) : Parcelable
