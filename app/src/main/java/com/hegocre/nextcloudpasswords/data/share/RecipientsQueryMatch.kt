package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

/**
 * Data class representing the response of the
 * [recipients endpoint](https://git.mdns.eu/nextcloud-passwords/passwords/-/wikis/Developers/Api/Share-API/Share-Recipients-Action).
 *
 * @property id The id of the matching element.
 * @property name The display name of the matching element.
 * @property type The type of the matching element (either "user" or "group").
 * @property context Additional information about the match.
 */
@Serializable
data class RecipientsQueryMatch(
    val id: String,
    val name: String,
    val type: String,
    val context: String
)
