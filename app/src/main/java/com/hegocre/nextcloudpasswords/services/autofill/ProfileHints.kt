package com.hegocre.nextcloudpasswords.services.autofill

import com.hegocre.nextcloudpasswords.services.autofill.ProfileAutofillField.*
import java.util.Locale

internal object ProfileHints {
    private val native = mapOf(
        "name" to NAME, "personName" to NAME, "personGivenName" to GIVEN_NAME,
        "personFamilyName" to FAMILY_NAME, "emailAddress" to EMAIL, "phone" to PHONE,
        "phoneNumber" to PHONE, "postalAddress" to STREET_ADDRESS, "postalCode" to POSTAL_CODE,
        "streetAddress" to ADDRESS_LINE_ONE, "extendedAddress" to ADDRESS_LINE_TWO,
        "addressLocality" to CITY, "addressRegion" to REGION, "addressCountry" to COUNTRY,
        "creditCardNumber" to CARD_NUMBER, "creditCardExpirationMonth" to CARD_MONTH,
        "creditCardExpirationYear" to CARD_YEAR, "creditCardExpirationDate" to CARD_EXPIRY
    )
    fun android(hints: Array<String>?) = hints?.singleOrNull()?.let { native[it] }

    // Only fall back to precise names and browser predictions for unmarked fields.
    private val names = mapOf(
        "firstname" to GIVEN_NAME, "givenname" to GIVEN_NAME, "vorname" to GIVEN_NAME,
        "lastname" to FAMILY_NAME, "familyname" to FAMILY_NAME, "surname" to FAMILY_NAME,
        "nachname" to FAMILY_NAME, "fullname" to NAME, "company" to ORGANIZATION,
        "firma" to ORGANIZATION, "email" to EMAIL, "emailaddress" to EMAIL,
        "telephone" to PHONE, "phone" to PHONE, "phonenumber" to PHONE, "telefon" to PHONE,
        "address1" to ADDRESS_LINE_ONE, "addressline1" to ADDRESS_LINE_ONE,
        "address2" to ADDRESS_LINE_TWO, "addressline2" to ADDRESS_LINE_TWO,
        "streetaddress" to STREET_ADDRESS, "city" to CITY, "stadt" to CITY, "ort" to CITY,
        "zipcode" to POSTAL_CODE, "zip" to POSTAL_CODE, "postcode" to POSTAL_CODE,
        "postalcode" to POSTAL_CODE, "plz" to POSTAL_CODE, "country" to COUNTRY,
        "countrycode" to COUNTRY_CODE, "bundesland" to REGION
    )
    private val predictions = mapOf(
        "NAME_FIRST" to GIVEN_NAME, "NAME_LAST" to FAMILY_NAME, "NAME_FULL" to NAME,
        "EMAIL_ADDRESS" to EMAIL, "PHONE_HOME_WHOLE_NUMBER" to PHONE, "COMPANY_NAME" to ORGANIZATION,
        "ADDRESS_HOME_LINE1" to ADDRESS_LINE_ONE, "ADDRESS_HOME_LINE2" to ADDRESS_LINE_TWO,
        "ADDRESS_HOME_STREET_ADDRESS" to STREET_ADDRESS, "ADDRESS_HOME_CITY" to CITY,
        "ADDRESS_HOME_STATE" to REGION, "ADDRESS_HOME_ZIP" to POSTAL_CODE, "ADDRESS_HOME_COUNTRY" to COUNTRY
    )
    fun web(hints: Array<String>?, attrs: Map<String, String>): Pair<String, ProfileAutofillField>? {
        val token = (attrs["autocomplete"] ?: hints?.joinToString(" ")).orEmpty().trim()
        if (token.isNotEmpty() && !token.equals("on", true)) return ProfileAutofillField.parse(hints, token)
        val type = attrs["type"].orEmpty().lowercase(Locale.ROOT)
        if (type !in setOf("", "text", "email", "tel", "select-one", "textarea")) return null
        val ids = listOfNotNull(attrs["id"], attrs["name"]).map { it.lowercase(Locale.ROOT).replace(Regex("[-_ ]"), "") }
        if (ids.any { it.contains(Regex("pass|login|username|otp|cvc|cvv|pin|codeverify|verification|captcha|card|security")) }) return null
        val candidates = ids.mapNotNull(names::get) +
            listOfNotNull(predictions[attrs["computed-autofill-hints"]], predictions[attrs["ua-autofill-hints"]],
                when (type) { "email" -> EMAIL; "tel" -> PHONE; else -> null })
        return "  " to (candidates.distinct().singleOrNull() ?: return null)
    }
}
