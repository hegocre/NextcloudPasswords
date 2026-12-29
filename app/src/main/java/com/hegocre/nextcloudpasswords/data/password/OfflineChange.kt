package com.hegocre.nextcloudpasswords.data.password

import kotlinx.serialization.Serializable
import java.util.UUID

/** Values are the same payloads the client would send online, including CSE. */
@Serializable
internal data class OfflineChange(
    val op: Operation,
    val value: Password,
    val attempted: Boolean = false,
    val conflict: Boolean = false,
    val history: List<Password> = emptyList(),
) {
    enum class Operation { CREATE, UPDATE, TRASH, RESTORE }
    enum class Action { SEND, APPLIED, REVIEW }

    fun createBody() = with(value) {
        NewPassword(password, label, username, url, notes, customFields, hash, cseType,
            cseKey, folder, edited, hidden, favorite)
    }

    fun updateBody() = with(value) {
        UpdatedPassword(id, revision, password, label, username, url, notes, customFields, hash,
            cseType, cseKey, folder, edited, hidden, favorite)
    }

    // Only compare user-controlled payload fields. The server assigns timestamps and status.
    fun sameContent(other: Password) = with(value) {
        label == other.label && username == other.username && password == other.password &&
            url == other.url && notes == other.notes && customFields == other.customFields &&
            folder == other.folder && favorite == other.favorite && hidden == other.hidden &&
            cseType == other.cseType && cseKey == other.cseKey && trashed == other.trashed
    }

    fun next(remote: List<Password>): Action {
        if (conflict) return Action.REVIEW
        if (op == Operation.CREATE) {
            // POST has no idempotency key. A lost acknowledgement must not cause another POST.
            if (!attempted) return Action.SEND
            val matches = remote.count { !it.shared && it.share == null && sameContent(it) }
            return if (matches == 1) Action.APPLIED else Action.REVIEW
        }
        val server = remote.singleOrNull { it.id == value.id } ?: return Action.REVIEW
        if (!server.editable || server.shared || server.share != null) return Action.REVIEW
        if (sameContent(server)) return Action.APPLIED
        if (server.revision != value.revision) return Action.REVIEW
        if (server.trashed != (op == Operation.RESTORE)) return Action.REVIEW
        return Action.SEND
    }

    companion object {
        fun create(input: NewPassword): OfflineChange = with(input) {
            val now = (System.currentTimeMillis() / 1000).toInt()
            OfflineChange(Operation.CREATE, Password(
                UUID.randomUUID().toString(), label, username, password, url, notes, customFields,
                0, "", hash, folder, "", null, false, cseType, cseKey, "", "", hidden,
                false, favorite, true, edited.takeIf { it > 0 } ?: now, now, now
            ))
        }

        fun edit(previous: OfflineChange?, original: Password, change: UpdatedPassword): OfflineChange {
            require(original.id == change.id && original.revision == change.revision)
            require(original.editable && !original.shared && original.share == null && !original.trashed)
            require(original.cseType == change.cseType)
            require(previous == null || (!previous.attempted && !previous.conflict &&
                previous.op in listOf(Operation.CREATE, Operation.UPDATE)))
            return with(change) {
                OfflineChange(previous?.op ?: Operation.UPDATE, original.copy(
                    password = password, label = label, username = username, url = url, notes = notes,
                    customFields = customFields, hash = hash, cseType = cseType, cseKey = cseKey,
                    updated = (System.currentTimeMillis() / 1000).toInt(),
                    folder = folder, edited = edited.takeIf { it > 0 } ?: (System.currentTimeMillis()/1000).toInt(),
                    hidden = hidden, favorite = favorite
                ), history = listOf(original.copy(created = original.updated)) + previous?.history.orEmpty().take(19))
            }
        }
    }
}
