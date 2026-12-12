package org.mhs.deenlypro.util

import org.json.JSONArray
import org.json.JSONObject

object JsonUtil {
    /**
     * Finds the first array (searching nested objects too) whose first element is an object
     * containing [requiredKey]. Keeps the parsers tolerant to small response-shape differences.
     */
    fun findObjectArray(node: JSONObject, requiredKey: String): JSONArray? {
        val keys = node.keys()
        while (keys.hasNext()) {
            val v = node.opt(keys.next())
            if (v is JSONArray && v.length() > 0 && v.optJSONObject(0)?.has(requiredKey) == true) return v
        }
        val keys2 = node.keys()
        while (keys2.hasNext()) {
            val v = node.opt(keys2.next())
            if (v is JSONObject) {
                val found = findObjectArray(v, requiredKey)
                if (found != null) return found
            }
        }
        return null
    }

    /** Returns the "data" object of an UmmahAPI envelope, or throws if the call was not successful. */
    fun ummahData(root: JSONObject): JSONObject {
        if (root.has("success") && !root.optBoolean("success", false)) {
            throw IllegalStateException(root.optString("error", "API error"))
        }
        return root.optJSONObject("data") ?: throw IllegalStateException("Missing data")
    }
}
