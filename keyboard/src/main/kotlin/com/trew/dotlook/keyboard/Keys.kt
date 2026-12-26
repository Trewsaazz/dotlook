package com.trew.dotlook.keyboard

import com.trew.dotlook.core.pref

enum class Act { SHIFT, DELETE, LETTERS, SYMBOLS, MORE, EMOJI, LANGUAGE, SPACE, ENTER }
enum class Page { LETTERS, SYMBOLS, MORE, NUMBERS, EMOJI }
enum class Shift { OFF, ONCE, LOCK }

/** One key: either [text] to type or an [act]. [weight] is its share of the row. */
data class Key(val text: String = "", val act: Act? = null, val weight: Float = 1f)

object KeyboardPrefs {
    val SPANISH = pref("kb_es", true)
    val ENGLISH = pref("kb_en", true)
    /** Language used last. */
    val NOW = pref("kb_lang", "es")
    val NUMBERS = pref("kb_numbers", true)
    val CAPS = pref("kb_caps", true)
    val PERIOD = pref("kb_period", true)
    val DOTS = pref("kb_dots", true)
    val HEIGHT = pref("kb_height", 50)
    /** 0 filled, 1 outline, 2 flat, 3 glass */
    val STYLE = pref("kb_style", 0); val ROUND = pref("kb_round", 12); val GAP = pref("kb_gap", 1f); val ACCENT = pref("kb_accent", true)
}

/** Which keys are where. No Android classes, so it can be tested alone. */
object Keys {
    private fun row(chars: String) = chars.map { Key("$it") }
    private fun act(a: Act, weight: Float = 1.5f) = Key(act = a, weight = weight)

    /** [corner] replaces the comma: "@" in e-mail fields and "/" in web addresses. */
    fun rows(page: Page, spanish: Boolean, numbers: Boolean, bothLanguages: Boolean, corner: String = ","): List<List<Key>> = when (page) {
        Page.LETTERS -> listOfNotNull(
            if (numbers) row("1234567890") else null,
            row("qwertyuiop"), row(if (spanish) "asdfghjklñ" else "asdfghjkl"),
            listOf(act(Act.SHIFT)) + row("zxcvbnm") + act(Act.DELETE),
            bottom(Act.SYMBOLS, bothLanguages, corner),
        )
        Page.SYMBOLS -> listOf(row("1234567890"), row("@#€_&-+()/"), listOf(act(Act.MORE)) + row("\"':;¡!¿?*") + act(Act.DELETE), bottom(Act.LETTERS, bothLanguages, corner))
        Page.MORE -> listOf(row("~`|•√π÷×§^"), row("£\$¢°={}\\%"), listOf(act(Act.SYMBOLS)) + row("[]<>©®™") + act(Act.DELETE), bottom(Act.LETTERS, bothLanguages, corner))
        Page.NUMBERS -> listOf(row("123-"), row("456+"), row("789") + act(Act.DELETE, 1f), row("*0#") + act(Act.ENTER, 1f), row(",./:") + act(Act.SPACE, 1f))
        Page.EMOJI -> listOf(listOf(act(Act.LETTERS), act(Act.SPACE, 4f), act(Act.DELETE), act(Act.ENTER)))
    }

    private fun bottom(switch: Act, bothLanguages: Boolean, corner: String) = listOfNotNull(
        act(switch), if (bothLanguages) act(Act.LANGUAGE, 1.1f) else act(Act.EMOJI, 1.1f), Key(corner), act(Act.SPACE, 4.2f), Key("."), act(Act.ENTER),
    )

    private val MORE = mapOf(
        "a" to "áàâäãåæª", "e" to "éèêë€", "i" to "íìîï", "o" to "óòôöõøœº", "u" to "úüùû", "n" to "ñ", "c" to "çć", "s" to "ßš", "y" to "ýÿ", "z" to "ž", "l" to "ł",
        "." to "…,;:!?¡¿", "," to ";'\"", "?" to "¿", "!" to "¡", "-" to "–—_", "\"" to "“”«»", "'" to "‘’`", "€" to "\$£¥¢", "\$" to "€£¥¢", "0" to "°", "1" to "½¼¹", "2" to "²", "3" to "³", "%" to "‰", "*" to "×·", "/" to "\\", "@" to ".",
    )

    /** What holding a key offers. The top letter row also gives digits while there is no number row. */
    fun variants(text: String, upper: Boolean, numbers: Boolean): List<String> {
        val digit = if (numbers) -1 else "qwertyuiop".indexOf(text)
        return listOfNotNull(if (digit >= 0) "${(digit + 1) % 10}" else null) + MORE[text].orEmpty().map { shown("$it", upper) }
    }

    /** ß and ª have no single capital letter, so they stay as they are. */
    fun shown(text: String, upper: Boolean): String = if (upper) text.uppercase().takeIf { it.length == text.length } ?: text else text

    fun tapShift(now: Shift, quick: Boolean): Shift = when (now) {
        Shift.OFF -> Shift.ONCE
        Shift.ONCE -> if (quick) Shift.LOCK else Shift.OFF
        Shift.LOCK -> Shift.OFF
    }

    /** Two spaces after a word become a full stop. [before] are the last two characters, the first space included. */
    fun endsSentence(before: CharSequence?): Boolean = before != null && before.length == 2 && before[1] == ' ' && (before[0].isLetterOrDigit() || before[0] in ")\"'»”")

    val EMOJI = ("😀 😃 😄 😁 😆 😅 😂 🤣 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔 🤐 😐 😑 😶 😏 😒 🙄 😬 😌 😔 😪 😴 😷 🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴 😵 🤯 🤠 🥳 😎 🤓 😕 😟 🙁 😮 😲 😳 🥺 😨 😰 😥 😢 😭 😱 😖 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 💀 💩 🤡 👻 👽 🤖 " +
        "👋 🤚 ✋ 👌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 👍 👎 ✊ 👊 👏 🙌 🤝 🙏 💪 👀 🧠 " +
        "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 💕 💯 💥 💫 💤 🔥 ✨ ⭐ 🌟 ⚡ ☀️ 🌙 ☁️ 🌧️ ❄️ 🌈 🌍 " +
        "🐶 🐱 🐭 🐰 🦊 🐻 🐼 🐸 🐵 🐔 🐧 🦄 🐝 🦋 🐢 🐙 🐟 🌵 🌲 🌴 🌹 🌻 🍀 " +
        "🍎 🍌 🍉 🍇 🍓 🍒 🍍 🥑 🍅 🥕 🌽 🥖 🧀 🍔 🍟 🍕 🌮 🥗 🍝 🍣 🍦 🍩 🍪 🎂 🍫 ☕ 🍺 🍷 🥂 " +
        "⚽ 🏀 🎾 🏆 🎮 🎲 🎸 🎧 🎬 🎨 🎁 🎉 🎈 🚗 🚌 🚲 ✈️ 🚀 🏠 🏖️ ⛰️ 📱 💻 📷 💡 🔋 🔑 🔒 📅 📌 ✏️ 📚 💰 🛒 ⏰ ✅ ❌ ❓ ❗ ➡️ ⬅️ ⬆️ ⬇️ ♻️ 🇪🇸 🇬🇧 🇺🇸").split(' ')
}
