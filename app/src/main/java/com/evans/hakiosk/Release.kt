package com.evans.hakiosk

import org.json.JSONObject

class ManifestFieldException(val field: String, message: String) : IllegalArgumentException("Manifest field '$field': $message")

data class Release(val code: Long, val version: String, val apk: String, val notes: String) {
    fun json() = JSONObject().put("versionCode", code).put("versionName", version).put("apkUrl", apk).put("releaseNotes", notes)
    companion object {
        fun parse(bytes: ByteArray) = parse(JSONObject(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()))
        fun parse(json: JSONObject): Release {
            fun required(key: String): Any {
                if (!json.has(key) || json.isNull(key)) throw ManifestFieldException(key, "missing")
                return json.get(key)
            }
            val number = required("versionCode")
            val code = when (number) { is Number -> number.toLong().takeIf { number.toDouble() == it.toDouble() }; is String -> number.toLongOrNull(); else -> null }
                ?: throw ManifestFieldException("versionCode", "must be an integer")
            if (code !in 1..Int.MAX_VALUE.toLong()) throw ManifestFieldException("versionCode", "out of range")
            fun string(key: String): String = required(key) as? String ?: throw ManifestFieldException(key, "must be a string")
            val version = string("versionName").also { if (it.isBlank()) throw ManifestFieldException("versionName", "must not be blank") }
            val apk = string("apkUrl").also { if (!Config.secureUrl(it)) throw ManifestFieldException("apkUrl", "must be an HTTPS URL") }
            return Release(code, version, apk, string("releaseNotes"))
        }
    }
}
