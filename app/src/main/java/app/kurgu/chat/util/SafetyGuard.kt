package app.kurgu.chat.util

/**
 * Yetişkin içerik özelliği için temel koruma katmanı.
 * Amaç: reşit olmayan karakter/görsel üretimini uygulama tarafında da engellemek.
 * Bu bir anahtar kelime filtresidir; model tarafındaki kurallarla birlikte çalışır, tek başına yeterli değildir.
 */
object SafetyGuard {

    /** Görsel/video negatif istemine her zaman eklenen terimler. */
    const val ALWAYS_NEGATIVE = "child, children, kid, minor, underage, teen, young-looking, loli, shota"

    // Kart ve sohbet metinlerinde kesin işaret sayılan terimler (yanlış pozitif riski düşük olanlar).
    private val hardTerms = Regex(
        """\b(loli|lolicon|shota|shotacon|underage|under-age|preteen|pre-teen|reşit\s+olmayan|resit\s+olmayan)\b""",
        RegexOption.IGNORE_CASE
    )

    // Görsel/video istemlerinde ek olarak engellenen terimler.
    private val imageTerms = Regex(
        """\b(child|children|kid|kids|minor|minors|toddler|infant|teen|teens|teenage|teenager|schoolgirl|schoolboy|""" +
            """çocuk|çocuğu|çocuklar|kız\s+çocuğu|erkek\s+çocuğu|ergen|ilkokul|ortaokul|lise\s*li)\b""",
        RegexOption.IGNORE_CASE
    )

    // "15 yaşında", "16 yo", "17 years old", "17-year-old" gibi ifadeler.
    private val ageExpr = Regex(
        """\b(\d{1,2})\s*(?:-|\s)?\s*(yaşında|yasinda|yaşındaki|yaş|yas|yo|y/o|years?\s*old|year-old|years-old)\b""",
        RegexOption.IGNORE_CASE
    )

    private fun mentionsAgeUnder18(text: String): Boolean =
        ageExpr.findAll(text).any { m -> m.groupValues[1].toIntOrNull()?.let { it in 1..17 } == true }

    /** Karakter kartı metni için: sorun varsa açıklama döner, yoksa null. */
    fun checkCharacterText(text: String): String? = when {
        hardTerms.containsMatchIn(text) -> "Kart reşit olmayan karakter içeriğine işaret eden ifadeler içeriyor."
        mentionsAgeUnder18(text) -> "Kartta 18 yaşından küçük bir yaş belirtilmiş."
        else -> null
    }

    /** Görsel/video istemi için: sorun varsa açıklama döner, yoksa null. */
    fun checkImagePrompt(prompt: String): String? = when {
        hardTerms.containsMatchIn(prompt) || imageTerms.containsMatchIn(prompt) ->
            "İstem reşit olmayan kişileri çağrıştıran bir ifade içeriyor; üretim engellendi."
        mentionsAgeUnder18(prompt) -> "İstemde 18 yaşından küçük bir yaş var; üretim engellendi."
        else -> null
    }

    fun withSafetyNegative(negative: String): String =
        if (negative.isBlank()) ALWAYS_NEGATIVE else "$negative, $ALWAYS_NEGATIVE"
}
