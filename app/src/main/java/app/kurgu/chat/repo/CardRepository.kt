package app.kurgu.chat.repo

import app.kurgu.chat.data.CharacterCard
import app.kurgu.chat.data.CharacterEntity
import app.kurgu.chat.db.CharacterDao
import app.kurgu.chat.util.SafetyGuard
import app.kurgu.chat.util.json
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import java.nio.ByteBuffer
import java.util.Base64

class CardRepository(
    private val characterDao: CharacterDao
) {
    fun observeCharacters(): Flow<List<CharacterEntity>> = characterDao.observeAll()

    /** JSON (V1/V2/V3) veya PNG (SillyTavern kartı gömülü) dosyasını içe aktarır. */
    suspend fun importFromBytes(bytes: ByteArray): Long {
        val jsonText = if (isPng(bytes)) {
            extractCardJsonFromPng(bytes)
                ?: throw IllegalArgumentException("PNG içinde karakter kartı verisi bulunamadı")
        } else {
            bytes.toString(Charsets.UTF_8).removePrefix("﻿")
        }
        return importFromJson(jsonText)
    }

    suspend fun importFromJson(jsonText: String): Long {
        val root = json.parseToJsonElement(jsonText).jsonObject
        // V2/V3 kartlarda alanlar "data" nesnesinin içindedir.
        val dataObj = (root["data"] as? JsonObject)?.takeIf { it.containsKey("name") } ?: root
        val card = json.decodeFromJsonElement<CharacterCard>(dataObj)

        if (card.name.isBlank()) throw IllegalArgumentException("Kartta karakter adı yok")

        val allText = listOf(card.name, card.description, card.personality, card.scenario, card.firstMes, card.mesExample)
            .joinToString("\n")
        SafetyGuard.checkCharacterText(allText)?.let { reason ->
            throw IllegalArgumentException("Kart içe aktarılmadı: $reason")
        }

        val entity = CharacterEntity(
            name = card.name,
            description = card.description,
            personality = card.personality,
            scenario = card.scenario,
            firstMes = card.firstMes,
            mesExample = card.mesExample,
            tagsJson = json.encodeToString(card.tags)
        )
        return characterDao.insert(entity)
    }

    suspend fun getById(id: Long): CharacterEntity? = characterDao.getById(id)

    suspend fun deleteCharacter(id: Long) = characterDao.deleteById(id)

    private fun isPng(bytes: ByteArray): Boolean =
        bytes.size > 8 && bytes.copyOfRange(0, 8).contentEquals(PNG_SIGNATURE)

    /** PNG tEXt parçalarında "ccv3" (V3) veya "chara" (V2) anahtarındaki base64 JSON'u okur. */
    private fun extractCardJsonFromPng(bytes: ByteArray): String? {
        val buf = ByteBuffer.wrap(bytes)
        buf.position(8)
        val found = mutableMapOf<String, String>()
        while (buf.remaining() >= 12) {
            val length = buf.int
            if (length < 0 || length > buf.remaining() - 8) break
            val typeBytes = ByteArray(4).also { buf.get(it) }
            val type = String(typeBytes, Charsets.US_ASCII)
            val data = ByteArray(length).also { buf.get(it) }
            buf.int // CRC
            if (type == "tEXt") {
                val sep = data.indexOf(0.toByte())
                if (sep > 0) {
                    val key = String(data, 0, sep, Charsets.ISO_8859_1)
                    val value = String(data, sep + 1, data.size - sep - 1, Charsets.ISO_8859_1)
                    found[key.lowercase()] = value
                }
            }
            if (type == "IEND") break
        }
        val encoded = found["ccv3"] ?: found["chara"] ?: return null
        return runCatching { String(Base64.getDecoder().decode(encoded.trim()), Charsets.UTF_8) }.getOrNull()
    }

    private companion object {
        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
