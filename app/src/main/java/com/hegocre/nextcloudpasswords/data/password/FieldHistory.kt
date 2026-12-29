package com.hegocre.nextcloudpasswords.data.password

import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.utils.crypto.sha1Hash
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

internal enum class HistoryKind { PASSWORD, USERNAME, LABEL, URL, NOTES, FOLDER, FAVORITE, CUSTOM }
internal data class HistoryField(val kind: HistoryKind, val label: String = "", val occurrence: Int = 0)
internal data class PastValue(val text: String, val timestamp: Int, val type: String? = null)
internal data class FieldHistory(
    val changes: Map<HistoryField, List<PastValue>>,
    val incomplete: Boolean,
    val stale: Boolean,
    val localOnly: Boolean
)

private val decoder = Json { ignoreUnknownKeys = true }

private fun Password.custom() = if (customFields.isBlank()) emptyList()
    else Json.decodeFromString<List<CustomField>>(customFields)

private fun Password.fields(): Map<HistoryField, PastValue> = buildMap {
    fun add(kind: HistoryKind, text: String) {
        put(HistoryField(kind), PastValue(text, created))
    }
    add(HistoryKind.PASSWORD, password)
    add(HistoryKind.USERNAME, username)
    add(HistoryKind.LABEL, label)
    add(HistoryKind.URL, url)
    add(HistoryKind.NOTES, notes)
    add(HistoryKind.FOLDER, folder)
    add(HistoryKind.FAVORITE, favorite.toString())
    val occurrences = mutableMapOf<String, Int>()
    for (field in custom()) {
        val index = occurrences.getOrDefault(field.label, 0)
        occurrences[field.label] = index + 1
        put(HistoryField(HistoryKind.CUSTOM, field.label, index), PastValue(field.value, created, field.type))
    }
}

/** Revisions use the revision UUID as id and omit the parent model's sharing fields. */
internal fun parseRevisions(parent: Password, body: String): Pair<String, List<Password>> {
    val obj = Json.parseToJsonElement(body).jsonObject
    require(obj.getValue("id").jsonPrimitive.content == parent.id)
    val head = obj.getValue("revision").jsonPrimitive.content
    val rows = obj.getValue("revisions").jsonArray.map { item ->
        val row = item.jsonObject
        decoder.decodeFromJsonElement<Password>(JsonObject(row + mapOf(
            "revision" to row.getValue("id"), "id" to JsonPrimitive(parent.id),
            "share" to JsonNull, "shared" to JsonPrimitive(false), "editable" to JsonPrimitive(false)
        )))
    }
    return head to rows.sortedByDescending { it.created }
}

internal suspend fun fieldHistory(
    current: Password, remote: Pair<String, List<Password>>?, keys: CSEv1Keychain?,
    drafts: List<Password> = emptyList()
): FieldHistory {
    val result = linkedMapOf<HistoryField, MutableList<PastValue>>()
    var incomplete = false
    var previous = current.fields()
    val rows = drafts + remote?.second.orEmpty().filterNot { it.revision == current.revision && drafts.isEmpty() }
    for (row in rows) {
        val fields = try {
            require(row.id == current.id)
            require(row.cseType == "none" || (row.cseType == "CSEv1r1" && row.cseKey.isNotEmpty()))
            checkNotNull(row.decrypt(keys)).fields()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            incomplete = true
            continue
        }
        for ((key, value) in fields) {
            val newer = previous[key]
            if (newer?.text != value.text || newer.type != value.type) {
                result.getOrPut(key) { mutableListOf() }.add(value)
            }
        }
        previous = fields
    }
    return FieldHistory(result, incomplete, remote != null && remote.first != current.revision, remote == null)
}

/** Rebuild the update from the current record, never from an old revision. */
internal fun Password.restoreField(field: HistoryField, value: PastValue, hashLength: Int): UpdatedPassword {
    require(editable && !trashed && !shared && share == null)
    val base = UpdatedPassword(id, revision, password, label, username, url, notes, customFields, hash,
        "none", "", folder, edited, hidden, favorite)
    val text = value.text
    return when (field.kind) {
        HistoryKind.PASSWORD -> base.copy(password = text, hash = text.sha1Hash().take(hashLength), edited = 0)
        HistoryKind.LABEL -> base.copy(label = text)
        HistoryKind.USERNAME -> base.copy(username = text)
        HistoryKind.NOTES -> base.copy(notes = text)
        HistoryKind.URL -> base.copy(url = text)
        HistoryKind.FOLDER -> base.copy(folder = text)
        HistoryKind.FAVORITE -> base.copy(favorite = text.toBooleanStrict())
        HistoryKind.CUSTOM -> {
            // Preserve unknown properties on unrelated fields.
            val fields = if (customFields.isBlank()) mutableListOf()
                else Json.parseToJsonElement(customFields).jsonArray.toMutableList()
            val parsed = custom()
            val index = parsed.indices.filter { parsed[it].label == field.label }.getOrNull(field.occurrence)
            val item = Json.encodeToJsonElement(CustomField(field.label, requireNotNull(value.type), text))
            if (index == null) fields.add(item) else fields[index] = item
            base.copy(customFields = JsonArray(fields).toString())
        }
    }
}
