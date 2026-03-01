package com.appswebnetkz.domofon.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class TagRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTags(): List<SavedTag> {
        val json = prefs.getString(KEY_TAGS_JSON, null) ?: return emptyList()
        return runCatching {
            val parsed = JSONArray(json)
            val tags = mutableListOf<SavedTag>()
            for (index in 0 until parsed.length()) {
                val obj = parsed.getJSONObject(index)
                tags += SavedTag(
                    id = obj.getString(KEY_ID),
                    name = obj.getString(KEY_NAME),
                    uidHex = obj.getString(KEY_UID_HEX),
                    keyType = obj.optString(KEY_KEY_TYPE, LEGACY_TYPE_LABEL),
                    scannedAt = obj.getLong(KEY_SCANNED_AT)
                )
            }
            tags.sortedByDescending { it.scannedAt }
        }.getOrDefault(emptyList())
    }

    fun saveOrUpdateTag(name: String, uidHex: String, keyType: String): SavedTag {
        val now = System.currentTimeMillis()
        val existing = getTags().toMutableList()

        val normalizedUid = uidHex.uppercase()
        val savedTag = SavedTag(
            id = UUID.randomUUID().toString(),
            name = name,
            uidHex = normalizedUid,
            keyType = keyType,
            scannedAt = now
        )
        existing += savedTag

        persistTags(existing)
        if (getActiveTagId() == null) {
            setActiveTag(savedTag.id)
        }
        return savedTag
    }

    fun removeTag(tagId: String) {
        val updated = getTags().filterNot { it.id == tagId }
        persistTags(updated)
        if (getActiveTagId() == tagId) {
            setActiveTag(updated.firstOrNull()?.id)
        }
    }

    fun setActiveTag(tagId: String?) {
        prefs.edit().putString(KEY_ACTIVE_TAG_ID, tagId).apply()
    }

    fun getActiveTagId(): String? = prefs.getString(KEY_ACTIVE_TAG_ID, null)

    fun getActiveTag(): SavedTag? {
        val activeId = getActiveTagId() ?: return null
        return getTags().firstOrNull { it.id == activeId }
    }

    private fun persistTags(tags: List<SavedTag>) {
        val array = JSONArray()
        tags.forEach { tag ->
            array.put(
                JSONObject()
                    .put(KEY_ID, tag.id)
                    .put(KEY_NAME, tag.name)
                    .put(KEY_UID_HEX, tag.uidHex)
                    .put(KEY_KEY_TYPE, tag.keyType)
                    .put(KEY_SCANNED_AT, tag.scannedAt)
            )
        }
        prefs.edit().putString(KEY_TAGS_JSON, array.toString()).apply()
    }

    private companion object {
        private const val PREFS_NAME = "saved_rfid_tags"
        private const val KEY_TAGS_JSON = "tags_json"
        private const val KEY_ACTIVE_TAG_ID = "active_tag_id"

        private const val KEY_ID = "id"
        private const val KEY_NAME = "name"
        private const val KEY_UID_HEX = "uid_hex"
        private const val KEY_KEY_TYPE = "key_type"
        private const val KEY_SCANNED_AT = "scanned_at"
        private const val LEGACY_TYPE_LABEL = "NFC UID (без типа)"
    }
}
