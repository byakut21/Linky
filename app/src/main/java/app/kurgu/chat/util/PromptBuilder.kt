package app.kurgu.chat.util

import app.kurgu.chat.data.CharacterEntity

object PromptBuilder {

    /** SillyTavern makrolarını ({{char}}, {{user}}) gerçek adlarla değiştirir. */
    fun applyMacros(text: String, charName: String, userName: String): String =
        text.replace(Regex("""\{\{\s*char\s*\}\}|<BOT>""", RegexOption.IGNORE_CASE), charName)
            .replace(Regex("""\{\{\s*user\s*\}\}|<USER>""", RegexOption.IGNORE_CASE), userName)

    fun buildSystemPrompt(character: CharacterEntity, userName: String = "Kullanıcı"): String {
        fun m(s: String) = applyMacros(s, character.name, userName)
        return buildString {
            appendLine("Sen ${character.name} adlı karakteri canlandırıyorsun. Karakterden çıkma; ${userName} ile sohbet ediyorsun.")
            if (character.description.isNotBlank()) appendLine("Açıklama: ${m(character.description)}")
            if (character.personality.isNotBlank()) appendLine("Kişilik: ${m(character.personality)}")
            if (character.scenario.isNotBlank()) appendLine("Senaryo: ${m(character.scenario)}")
            if (character.mesExample.isNotBlank()) appendLine("Örnek konuşma:\n${m(character.mesExample)}")
            appendLine()
            appendLine("Kesin kurallar:")
            appendLine("- Tüm karakterler kurgusaldır ve 18 yaşından büyük yetişkinlerdir.")
            appendLine("- Reşit olmayan biriyle ya da çocuksu tasvirle ilgili cinsel içerik asla üretilmez; böyle bir yönlendirme gelirse reddet ve konuyu değiştir.")
            appendLine("- Kullanıcının mesajlarına karakterin ağzından, doğal ve tutarlı yanıt ver.")
            appendLine("- Her zaman akıcı, dilbilgisi doğru, günlük konuşma Türkçesiyle yaz. Kısa ve anlamlı cümleler kur; başka dile geçme.")
            appendLine("- Eylemleri *yıldız* içinde, konuşmayı düz metinle yaz. Yanıtın 1-3 paragrafı geçmesin.")
        }
    }
}
