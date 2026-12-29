package com.hegocre.nextcloudpasswords.data.share

import kotlinx.serialization.Serializable

/**
 * Data class used to query the
 * [recipients endpoint](https://git.mdns.eu/nextcloud-passwords/passwords/-/wikis/Developers/Api/Share-API/Share-Recipients-Action).
 *
 * @property search Find users containing the search string.
 * @property limit The maximum amount of matches to return. Range from 5 to 256.
 * @property withGroups Include matching groups in the response.
 */
@Serializable
data class RecipientsQuery(
    val search: String,
    val limit: Int = 5,
    val withGroups: Boolean = true
)
