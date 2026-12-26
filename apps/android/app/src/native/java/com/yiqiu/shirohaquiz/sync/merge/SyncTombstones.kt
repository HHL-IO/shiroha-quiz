package com.yiqiu.shirohaquiz.sync.merge

import org.json.JSONObject

/**
 * Lightweight delete/remove tombstones used during LAN bidirectional merge so deletions
 * made on one device propagate to the other instead of being resurrected by union merge.
 * If an item is later re-created / re-added with a timestamp strictly newer than its tombstone,
 * the newer activity wins cleanly.
 */
internal data class SyncTombstones(
    val deletedBanks: Map<String, Long> = emptyMap(),
    val deletedQuestions: Map<String, Long> = emptyMap(),
    val removedWrong: Map<String, Long> = emptyMap(),
    val removedFavorites: Map<String, Long> = emptyMap(),
    val removedSlashed: Map<String, Long> = emptyMap()
) {
    val isEmpty: Boolean
        get() = deletedBanks.isEmpty() &&
            deletedQuestions.isEmpty() &&
            removedWrong.isEmpty() &&
            removedFavorites.isEmpty() &&
            removedSlashed.isEmpty()

    fun merge(other: SyncTombstones): SyncTombstones = SyncTombstones(
        deletedBanks = mergeTimestampMaps(deletedBanks, other.deletedBanks),
        deletedQuestions = mergeTimestampMaps(deletedQuestions, other.deletedQuestions),
        removedWrong = mergeTimestampMaps(removedWrong, other.removedWrong),
        removedFavorites = mergeTimestampMaps(removedFavorites, other.removedFavorites),
        removedSlashed = mergeTimestampMaps(removedSlashed, other.removedSlashed)
    )

    fun withDeletedBank(bankId: String, at: Long = System.currentTimeMillis()): SyncTombstones =
        copy(deletedBanks = deletedBanks + (bankId to maxOf(deletedBanks[bankId] ?: 0L, at)))

    fun withDeletedQuestion(bankId: String, questionId: String, at: Long = System.currentTimeMillis()): SyncTombstones {
        val key = "$bankId#$questionId"
        return copy(deletedQuestions = deletedQuestions + (key to maxOf(deletedQuestions[key] ?: 0L, at)))
    }

    fun withRemovedWrong(bankId: String, questionId: String, at: Long = System.currentTimeMillis()): SyncTombstones {
        val key = "$bankId#$questionId"
        return copy(removedWrong = removedWrong + (key to maxOf(removedWrong[key] ?: 0L, at)))
    }

    fun withRemovedWrongBatch(entries: Iterable<Pair<String, String>>, at: Long = System.currentTimeMillis()): SyncTombstones {
        val next = removedWrong.toMutableMap()
        entries.forEach { (bankId, questionId) ->
            val key = "$bankId#$questionId"
            next[key] = maxOf(next[key] ?: 0L, at)
        }
        return copy(removedWrong = next)
    }

    fun withRemovedFavorite(bankId: String, questionId: String, at: Long = System.currentTimeMillis()): SyncTombstones {
        val key = "$bankId#$questionId"
        return copy(removedFavorites = removedFavorites + (key to maxOf(removedFavorites[key] ?: 0L, at)))
    }

    fun withRemovedSlashed(bankId: String, questionKey: String, at: Long = System.currentTimeMillis()): SyncTombstones {
        val key = "$bankId#$questionKey"
        return copy(removedSlashed = removedSlashed + (key to maxOf(removedSlashed[key] ?: 0L, at)))
    }

    fun toJson(): JSONObject = JSONObject()
        .put("deletedBanks", mapToJson(deletedBanks))
        .put("deletedQuestions", mapToJson(deletedQuestions))
        .put("removedWrong", mapToJson(removedWrong))
        .put("removedFavorites", mapToJson(removedFavorites))
        .put("removedSlashed", mapToJson(removedSlashed))

    fun canonicalJson(): JSONObject = toJson()

    companion object {
        val EMPTY = SyncTombstones()

        fun fromJson(obj: JSONObject?): SyncTombstones {
            if (obj == null) return EMPTY
            return SyncTombstones(
                deletedBanks = jsonToMap(obj.optJSONObject("deletedBanks")),
                deletedQuestions = jsonToMap(obj.optJSONObject("deletedQuestions")),
                removedWrong = jsonToMap(obj.optJSONObject("removedWrong")),
                removedFavorites = jsonToMap(obj.optJSONObject("removedFavorites")),
                removedSlashed = jsonToMap(obj.optJSONObject("removedSlashed"))
            )
        }

        private fun mergeTimestampMaps(a: Map<String, Long>, b: Map<String, Long>): Map<String, Long> {
            if (a.isEmpty()) return b.toSortedMap()
            if (b.isEmpty()) return a.toSortedMap()
            val out = sortedMapOf<String, Long>()
            (a.keys + b.keys).forEach { key ->
                val ts = maxOf(a[key] ?: 0L, b[key] ?: 0L)
                if (ts > 0L) out[key] = ts
            }
            return out
        }

        private fun mapToJson(map: Map<String, Long>): JSONObject {
            val obj = JSONObject()
            map.toSortedMap().forEach { (k, v) -> obj.put(k, v) }
            return obj
        }

        private fun jsonToMap(obj: JSONObject?): Map<String, Long> {
            if (obj == null) return emptyMap()
            val out = sortedMapOf<String, Long>()
            obj.keys().forEach { key ->
                val ts = obj.optLong(key, 0L)
                if (key.isNotBlank() && ts > 0L) out[key] = ts
            }
            return out
        }
    }
}
