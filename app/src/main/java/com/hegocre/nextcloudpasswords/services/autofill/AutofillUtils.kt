package com.hegocre.nextcloudpasswords.services.autofill

import android.os.Parcelable
import android.app.assist.AssistStructure
import kotlinx.parcelize.Parcelize

data class PasswordAutofillData(val id: String?, val label: String, val username: String?, val password: String?)   

@Parcelize
data class SaveData(
    val label: String,
    val username: String,
    val password: String,
    val url: String,
) : Parcelable

sealed class AutofillData : Parcelable {
    interface IsAutofill {
        val structures: List<AssistStructure>

        /**
         * Fill only the password fields. Set when the suggestion was picked on the password
         * field, so that a username the user has already typed stays as it is.
         */
        val passwordOnly: Boolean
    }

    interface IsSave {
        val saveData: SaveData
    }

    @Parcelize
    data class FromId(
        val id: String, 
        override val structures: List<AssistStructure>,
        override val passwordOnly: Boolean = false
    ) : AutofillData(), IsAutofill

    @Parcelize
    data class ChoosePwd(
        val searchHint: String, 
        override val structures: List<AssistStructure>,
        override val passwordOnly: Boolean = false,
        val nothingMatched: Boolean = false
    ) : AutofillData(), IsAutofill {
        /** Starts empty if nothing matched, so that the list shows all passwords. */
        val searchQuery: String
            get() = if (nothingMatched) "" else searchHint
    }

    @Parcelize
    data class SaveAutofill(
        val searchHint: String,
        override val saveData: SaveData,
        override val structures: List<AssistStructure>, 
        override val passwordOnly: Boolean = false
    ) : AutofillData(), IsAutofill, IsSave

    @Parcelize
    data class Save(
        val searchHint: String,
        override val saveData: SaveData
    ) : AutofillData(), IsSave

    fun isAutofill(): Boolean {
        return when (this) {
            is IsAutofill -> true
            else -> false
        }
    }

    fun isSave(): Boolean {
        return when (this) {
            is IsSave -> true
            else -> false
        }
    }
}

data class ListDecryptionStateNonNullable<T>(
    val decryptedList: List<T> = emptyList(),
    val isLoading: Boolean = false,
    val notAllDecrypted: Boolean = false
)