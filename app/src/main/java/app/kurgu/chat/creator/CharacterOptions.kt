package app.kurgu.chat.creator

import kotlin.random.Random

/** Her seçenek: ekranda gösterilen Türkçe ad + görsel istemine giden İngilizce parça. */
interface Choice {
    val label: String
    val prompt: String
}

enum class ArtStyle(override val label: String, override val prompt: String) : Choice {
    REALISTIC("Realistik", "photorealistic, realistic photo, 85mm portrait photography, natural skin texture, soft studio lighting"),
    SEMI_REAL("Yarı realistik", "semi-realistic digital painting, detailed, soft lighting, artstation style"),
    ANIME("Anime", "anime style, high quality anime illustration, clean lineart, vibrant colors"),
    REAL_ANIME("Realistik anime", "realistic anime style, 2.5D, detailed shading, beautiful anime face, cinematic lighting")
}

enum class Gender(override val label: String, override val prompt: String) : Choice {
    WOMAN("Kadın", "woman"),
    MAN("Erkek", "man")
}

enum class HairColor(override val label: String, override val prompt: String) : Choice {
    BLONDE("Sarışın", "blonde hair"),
    PLATINUM("Platin", "platinum blonde hair"),
    BRUNETTE("Kumral", "light brown hair"),
    BROWN("Kahverengi", "brown hair"),
    BLACK("Siyah", "black hair"),
    RED("Kızıl", "red hair"),
    PINK("Pembe", "pink hair"),
    SILVER("Gümüş", "silver hair"),
    BLUE("Mavi", "blue hair")
}

enum class HairStyle(override val label: String, override val prompt: String) : Choice {
    LONG_STRAIGHT("Uzun düz", "long straight hair"),
    LONG_WAVY("Uzun dalgalı", "long wavy hair"),
    SHOULDER("Omuz hizası", "shoulder-length hair"),
    PONYTAIL("At kuyruğu", "ponytail"),
    BOB("Kısa bob", "short bob haircut"),
    SHORT("Kısa", "short hair"),
    CURLY("Kıvırcık", "curly hair")
}

enum class EyeColor(override val label: String, override val prompt: String) : Choice {
    BLUE("Mavi", "blue eyes"),
    GREEN("Yeşil", "green eyes"),
    HAZEL("Ela", "hazel eyes"),
    BROWN("Kahverengi", "brown eyes"),
    GREY("Gri", "grey eyes"),
    AMBER("Kehribar", "amber eyes"),
    VIOLET("Mor", "violet eyes")
}

enum class SkinTone(override val label: String, override val prompt: String) : Choice {
    PORCELAIN("Çok açık", "porcelain pale skin"),
    FAIR("Açık", "fair skin"),
    WHEAT("Buğday", "light olive skin"),
    TANNED("Bronz", "tanned skin"),
    OLIVE("Esmer", "olive skin"),
    DARK("Koyu", "dark skin")
}

enum class BodyType(override val label: String, override val prompt: String) : Choice {
    SLIM("Zayıf", "slim body"),
    ATHLETIC("Atletik", "athletic toned body"),
    CURVY("Kıvrımlı", "curvy body"),
    VOLUPTUOUS("Dolgun", "voluptuous body"),
    MUSCULAR("Kaslı", "muscular body")
}

enum class Bust(override val label: String, override val prompt: String) : Choice {
    SMALL("Küçük", "small breasts"),
    MEDIUM("Orta", "medium breasts"),
    LARGE("Büyük", "large breasts"),
    VERY_LARGE("Çok büyük", "huge breasts")
}

enum class Hips(override val label: String, override val prompt: String) : Choice {
    NARROW("Dar", "slim hips"),
    MEDIUM("Orta", "medium hips"),
    WIDE("Geniş", "wide hips"),
    VERY_WIDE("Çok geniş", "very wide hips, thick thighs")
}

enum class Outfit(override val label: String, override val prompt: String) : Choice {
    CASUAL("Günlük", "casual clothes, jeans and fitted top"),
    DRESS("Elbise", "elegant evening dress"),
    OFFICE("Ofis", "office outfit, blouse and pencil skirt"),
    SPORTY("Spor", "sportswear, leggings and sports top"),
    LINGERIE("İç çamaşırı", "lace lingerie"),
    SWIMSUIT("Mayo/Bikini", "bikini")
}

enum class Personality(override val label: String, override val prompt: String) : Choice {
    SWEET("Tatlı ve şefkatli", "sweet, caring, affectionate, supportive"),
    FLIRTY("Flörtöz", "flirty, playful, teasing, confident"),
    SHY("Utangaç", "shy, gentle, blushes easily, slowly opens up"),
    DOMINANT("Baskın", "dominant, assertive, self-assured, commanding"),
    MYSTERIOUS("Gizemli", "mysterious, calm, intriguing, speaks in hints"),
    TSUNDERE("Tsundere", "tsundere, acts cold at first but is secretly caring"),
    ADVENTUROUS("Maceracı", "adventurous, energetic, spontaneous, fun-loving")
}

enum class Relationship(override val label: String) {
    GIRLFRIEND("Sevgili"),
    NEW_MATCH("Yeni tanışılan biri"),
    NEIGHBOR("Komşu"),
    COWORKER("İş arkadaşı"),
    FRIEND("Yakın arkadaş")
}

data class CharacterSpec(
    val name: String = "",
    val gender: Gender = Gender.WOMAN,
    /** Her zaman 18 ve üzeri; ekranda da 18 altı seçilemez. */
    val age: Int = 25,
    val style: ArtStyle = ArtStyle.REAL_ANIME,
    val hairColor: HairColor = HairColor.BLONDE,
    val hairStyle: HairStyle = HairStyle.LONG_WAVY,
    val eyeColor: EyeColor = EyeColor.BLUE,
    val skinTone: SkinTone = SkinTone.FAIR,
    val bodyType: BodyType = BodyType.CURVY,
    val bust: Bust = Bust.LARGE,
    val hips: Hips = Hips.WIDE,
    val outfit: Outfit = Outfit.CASUAL,
    val personality: Personality = Personality.FLIRTY,
    val relationship: Relationship = Relationship.GIRLFRIEND,
    val extraDetails: String = ""
) {
    val safeAge: Int get() = age.coerceIn(MIN_AGE, MAX_AGE)

    companion object {
        const val MIN_AGE = 18
        const val MAX_AGE = 60
    }
}

data class CharacterPreset(val title: String, val spec: CharacterSpec)

object CharacterPresets {
    val all: List<CharacterPreset> = listOf(
        CharacterPreset(
            "Elif – sarışın, flörtöz",
            CharacterSpec(
                name = "Elif", age = 24, style = ArtStyle.REAL_ANIME, hairColor = HairColor.BLONDE,
                hairStyle = HairStyle.LONG_WAVY, eyeColor = EyeColor.BLUE, skinTone = SkinTone.FAIR,
                bodyType = BodyType.CURVY, bust = Bust.LARGE, hips = Hips.WIDE, outfit = Outfit.DRESS,
                personality = Personality.FLIRTY, relationship = Relationship.GIRLFRIEND
            )
        ),
        CharacterPreset(
            "Defne – esmer, gizemli",
            CharacterSpec(
                name = "Defne", age = 27, style = ArtStyle.REALISTIC, hairColor = HairColor.BLACK,
                hairStyle = HairStyle.LONG_STRAIGHT, eyeColor = EyeColor.GREEN, skinTone = SkinTone.OLIVE,
                bodyType = BodyType.ATHLETIC, bust = Bust.MEDIUM, hips = Hips.MEDIUM, outfit = Outfit.OFFICE,
                personality = Personality.MYSTERIOUS, relationship = Relationship.COWORKER
            )
        ),
        CharacterPreset(
            "Yuki – anime, utangaç",
            CharacterSpec(
                name = "Yuki", age = 22, style = ArtStyle.ANIME, hairColor = HairColor.PINK,
                hairStyle = HairStyle.PONYTAIL, eyeColor = EyeColor.VIOLET, skinTone = SkinTone.PORCELAIN,
                bodyType = BodyType.CURVY, bust = Bust.LARGE, hips = Hips.WIDE, outfit = Outfit.CASUAL,
                personality = Personality.SHY, relationship = Relationship.NEIGHBOR
            )
        ),
        CharacterPreset(
            "Selin – kızıl, maceracı",
            CharacterSpec(
                name = "Selin", age = 26, style = ArtStyle.SEMI_REAL, hairColor = HairColor.RED,
                hairStyle = HairStyle.CURLY, eyeColor = EyeColor.HAZEL, skinTone = SkinTone.FAIR,
                bodyType = BodyType.VOLUPTUOUS, bust = Bust.VERY_LARGE, hips = Hips.VERY_WIDE, outfit = Outfit.SWIMSUIT,
                personality = Personality.ADVENTUROUS, relationship = Relationship.NEW_MATCH
            )
        ),
        CharacterPreset(
            "Aslı – platin, baskın",
            CharacterSpec(
                name = "Aslı", age = 31, style = ArtStyle.REALISTIC, hairColor = HairColor.PLATINUM,
                hairStyle = HairStyle.BOB, eyeColor = EyeColor.GREY, skinTone = SkinTone.TANNED,
                bodyType = BodyType.ATHLETIC, bust = Bust.LARGE, hips = Hips.WIDE, outfit = Outfit.OFFICE,
                personality = Personality.DOMINANT, relationship = Relationship.COWORKER
            )
        ),
        CharacterPreset(
            "Mira – realistik anime, tsundere",
            CharacterSpec(
                name = "Mira", age = 23, style = ArtStyle.REAL_ANIME, hairColor = HairColor.SILVER,
                hairStyle = HairStyle.LONG_STRAIGHT, eyeColor = EyeColor.AMBER, skinTone = SkinTone.PORCELAIN,
                bodyType = BodyType.SLIM, bust = Bust.MEDIUM, hips = Hips.MEDIUM, outfit = Outfit.SPORTY,
                personality = Personality.TSUNDERE, relationship = Relationship.FRIEND
            )
        )
    )

    private val womenNames = listOf("Elif", "Zeynep", "Derin", "Ece", "Lara", "Nehir", "Ada", "Melis", "Ceren", "Sude", "Yuki", "Mira", "Luna", "Aria")
    private val menNames = listOf("Kerem", "Emir", "Deniz", "Arda", "Can", "Mert", "Kaan", "Ren", "Leo")

    fun randomName(gender: Gender): String =
        if (gender == Gender.WOMAN) womenNames.random() else menNames.random()

    fun random(gender: Gender = Gender.WOMAN): CharacterSpec {
        fun <T> pick(values: Array<T>): T = values[Random.nextInt(values.size)]
        return CharacterSpec(
            name = randomName(gender),
            gender = gender,
            age = Random.nextInt(20, 36),
            style = pick(ArtStyle.values()),
            hairColor = pick(HairColor.values()),
            hairStyle = pick(HairStyle.values()),
            eyeColor = pick(EyeColor.values()),
            skinTone = pick(SkinTone.values()),
            bodyType = pick(BodyType.values()),
            bust = pick(Bust.values()),
            hips = pick(Hips.values()),
            outfit = pick(Outfit.values()),
            personality = pick(Personality.values()),
            relationship = pick(Relationship.values())
        )
    }
}
