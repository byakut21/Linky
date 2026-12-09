package app.kurgu.chat.util

import app.kurgu.chat.data.Attachment
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = false
}

fun List<Attachment>.toJsonString(): String = json.encodeToString(this)
