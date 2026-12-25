package com.example.facefinder

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class SavedFaceProfile(
    val name: String,
    val embedding: FloatArray
)

object GistSyncManager {
    private const val FILE_NAME = "face_folio_profiles.json"

    val isConfigured: Boolean
        get() = BuildConfig.GIST_ID.isNotBlank() && BuildConfig.GIST_TOKEN.isNotBlank()

    suspend fun fetchProfiles(): Result<List<SavedFaceProfile>> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Missing GIST_ID or GIST_TOKEN"))
        }

        runCatching {
            val conn = openConnection("GET")
            try {
                val code = conn.responseCode
                val body = readStream(if (code in 200..299) conn.inputStream else conn.errorStream)
                if (code !in 200..299) {
                    error("Sync failed (HTTP $code)")
                }

                val root = JSONObject(body)
                val files = root.optJSONObject("files") ?: return@runCatching emptyList()
                val fileObj = files.optJSONObject(FILE_NAME) ?: return@runCatching emptyList()
                val rawContent = fileObj.optString("content", "{}").ifBlank { "{}" }
                val json = JSONObject(rawContent)

                val profiles = mutableListOf<SavedFaceProfile>()
                val keys = json.keys()
                while (keys.hasNext()) {
                    val name = keys.next()
                    val arr = json.optJSONArray(name) ?: continue
                    val vector = FloatArray(arr.length()) { i -> arr.getDouble(i).toFloat() }
                    if (vector.isNotEmpty()) {
                        profiles.add(SavedFaceProfile(name = name, embedding = vector))
                    }
                }
                profiles.sortedBy { it.name.lowercase() }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun saveProfile(name: String, embedding: FloatArray): Result<List<SavedFaceProfile>> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) {
                return@withContext Result.failure(IllegalStateException("Missing GIST_ID or GIST_TOKEN"))
            }

            runCatching {
                val existing = fetchProfiles().getOrDefault(emptyList()).toMutableList()
                existing.removeAll { it.name.equals(name.trim(), ignoreCase = true) }
                existing.add(SavedFaceProfile(name = name.trim(), embedding = embedding))

                val contentJson = JSONObject()
                existing.forEach { profile ->
                    val arr = JSONArray()
                    profile.embedding.forEach { value -> arr.put(value.toDouble()) }
                    contentJson.put(profile.name, arr)
                }

                val payload = JSONObject().put(
                    "files",
                    JSONObject().put(
                        FILE_NAME,
                        JSONObject().put("content", contentJson.toString())
                    )
                )

                val conn = openConnection("PATCH").apply {
                    doOutput = true
                }
                try {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(payload.toString())
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        val err = readStream(conn.errorStream)
                        error("Save failed (HTTP $code): $err")
                    }
                } finally {
                    conn.disconnect()
                }

                existing.sortedBy { it.name.lowercase() }
            }
        }

    private fun openConnection(method: String): HttpURLConnection {
        val url = URL("https://github.com{BuildConfig.GIST_ID.trim()}")
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer ${BuildConfig.GIST_TOKEN.trim()}")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
    }

    private fun readStream(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }
}
