package com.hegocre.nextcloudpasswords.utils.common

import android.util.Patterns
import android.webkit.URLUtil

fun String.isValidEmail(): Boolean {
    return this.isBlank() || Patterns.EMAIL_ADDRESS.matcher(this).matches()
}

fun String.isValidURL(): Boolean {
    return this.isBlank() || URLUtil.isValidUrl(this) || URLUtil.isValidUrl("http://${this}")
}