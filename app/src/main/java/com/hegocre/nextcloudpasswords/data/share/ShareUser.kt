package com.hegocre.nextcloudpasswords.data.share

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable

@Parcelize
@Serializable
data class ShareUser(
    val id: String,
    val name: String
) : Parcelable

