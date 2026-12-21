package com.hegocre.nextcloudpasswords.data.otp

import com.hegocre.nextcloudpasswords.R

sealed class OtpParseException(val stringResId: Int) : IllegalArgumentException() {
    class InvalidUrl(resId: Int = R.string.error_invalid_otp_url) : OtpParseException(resId)
    class InvalidType(resId: Int = R.string.error_invalid_otp_type) : OtpParseException(resId)
    class MissingSecret(resId: Int = R.string.error_missing_secret) : OtpParseException(resId)
    class InvalidSecret(resId: Int = R.string.error_invalid_secret) : OtpParseException(resId)
    class InvalidAlgorithm(resId: Int = R.string.error_invalid_algorithm) : OtpParseException(resId)
    class MissingCounter(resId: Int = R.string.error_missing_counter) : OtpParseException(resId)
    class InvalidDigits(resId: Int = R.string.error_invalid_digits) : OtpParseException(resId)
    class InvalidPeriod(resId: Int = R.string.error_invalid_period) : OtpParseException(resId)
}