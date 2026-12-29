package com.hegocre.nextcloudpasswords.data.password

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class FieldHistoryTest {
    private val now = Password(
        "entry", "Demo", "user", "new", "https://example.org", "new notes",
        """[{"label":"A","type":"text","value":"1"},{"label":"B","type":"secret","value":"2"}]""",
        0, "GOOD", "current-hash", "folder", "head", null, false, "none", "", "", "test",
        false, false, false, true, 10, 1, 200
    )
    private val old = now.copy(password = "old", username = "other", revision = "r1", created = 100)

    @Test fun serverRevisionsUseParentIdAndSkipUnchangedFields() = runBlocking {
        val records = listOf(old, now.copy(created = 200), old.copy(created = 150, revision = "r2"))
        val raw = records.map { row ->
            JsonObject((Json.encodeToJsonElement(row).jsonObject - setOf("revision", "share", "shared", "editable")) +
                mapOf("id" to JsonPrimitive(row.revision), "future" to JsonPrimitive(1)))
        }
        val payload = """{"id":"entry","revision":"head","revisions":${JsonArray(raw)}}"""
        assertThrows(IllegalArgumentException::class.java) { parseRevisions(now.copy(id = "wrong"), payload) }
        val history = fieldHistory(now, parseRevisions(now, payload), null)
        assertFalse(history.stale)
        assertEquals(2, history.changes.size)
        assertEquals(PastValue("old", 150), history.changes.getValue(HistoryField(HistoryKind.PASSWORD)).single())
    }

    @Test fun restoreOnlyTheSelectedValue() {
        val user = now.restoreField(HistoryField(HistoryKind.USERNAME), PastValue("prior", 10), 40)
        assertEquals("prior", user.username)
        assertEquals(now.revision, user.revision)
        assertEquals(now.password, user.password)
        assertEquals(now.hash, user.hash)
        assertEquals(now.customFields, user.customFields)
        val restored = now.restoreField(HistoryField(HistoryKind.PASSWORD), PastValue("old", 10), 12)
        assertEquals(12, restored.hash.length)
        assertEquals(0, restored.edited)
        assertEquals(now.notes, restored.notes)
        assertEquals(now.username, restored.username)
        assertThrows(IllegalArgumentException::class.java) {
            now.copy(shared = true).restoreField(HistoryField(HistoryKind.PASSWORD), PastValue("old", 1), 40)
        }
    }

    @Test fun customFieldsIndependentAndDeletedValuesReusable() = runBlocking {
        val before = old.copy(customFields = """[{"label":"B","type":"secret","value":"3"},{"label":"C","type":"text","value":"4"}]""")
        val changes = fieldHistory(now, "head" to listOf(before), null).changes
        for (label in listOf("B", "C")) {
            val key = HistoryField(HistoryKind.CUSTOM, label)
            val restored = now.restoreField(key, changes.getValue(key).single(), 40)
            val fields = Json.decodeFromString<List<CustomField>>(restored.customFields)
            assertEquals("1", fields.first().value)
            assertEquals(if (label == "B") "3" else "2", fields[1].value)
            assertEquals("secret", fields[1].type)
            assertEquals(if (label == "C") 3 else 2, fields.size)
        }
    }

    @Test fun unavailableKeysAndConcurrentUpdatesAreExplicit() = runBlocking {
        val hidden = old.copy(cseType = "CSEv1r1", cseKey = "missing")
        val history = fieldHistory(now, "new-head" to listOf(hidden, old), null)
        assertTrue(history.incomplete)
        assertTrue(history.stale)
        assertFalse(history.changes.isEmpty())
        val offline = fieldHistory(now, null, null, listOf(old))
        assertTrue(offline.localOnly)
        assertEquals(2, offline.changes.size)
    }
}
