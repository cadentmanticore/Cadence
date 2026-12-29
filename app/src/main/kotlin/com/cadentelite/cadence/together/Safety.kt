package com.cadentelite.cadence.together

import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.serialization.Serializable

/** What a host decided for their room. */
@Serializable
data class RoomRules(
    val name: String = "",
    val description: String = "",
    val access: Access = Access.PRIVATE,
    val password: String = "",
    val askBeforeJoin: Boolean = true,
    val allowGuests: Boolean = true,
    val maxPeople: Int = 10,
    val allowSuggestions: Boolean = true,
    val allowChat: Boolean = true,
    val allowSharing: Boolean = true,
    val blockLinks: Boolean = true,
    val slowModeSeconds: Int = 3,
    val allowExplicit: Boolean = false,
    val blockedWords: String = "",
    val houseRules: String = "Be kind. No sexual content. No spam.",
)

@Serializable
enum class Access(val label: String, val help: String) {
    PRIVATE("Private", "Only people you give the code to"),
    PASSWORD("Password", "Code and password are both needed"),
    PUBLIC("Public", "Listed in room search"),
}

/** Text filtering and the small proofs used at the door. No Android code, so it is unit tested. */
object Safety {
    // Matched as whole words after undoing common disguises.
    private val blocked = setOf(
        "porn", "porno", "pornography", "xxx", "nsfw", "sex", "sexy", "sexual", "nude", "nudes", "naked", "hentai",
        "onlyfans", "blowjob", "handjob", "cum", "dick", "cock", "penis", "vagina", "pussy", "boobs", "tits", "anal",
        "orgasm", "erotic", "fetish", "incest", "rape", "loli", "shota", "childporn", "pedo", "pedophile", "horny",
        "masturbate", "masturbation", "escort", "slut", "whore",
    )
    private val disguises = mapOf('0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '@' to 'a', '$' to 's', '!' to 'i')
    private val link = Regex("""(https?://|www\.|\b[a-z0-9-]+\.(com|net|org|io|gg|me|ly|xyz|app|co)\b)""", RegexOption.IGNORE_CASE)

    fun isAllowed(text: String, extra: String = ""): Boolean {
        val plain = text.lowercase().map { disguises[it] ?: it }.joinToString("")
        val words = plain.split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        // Also catches letters spaced out one by one, as in "p o r n".
        val joined = words.fold(mutableListOf(StringBuilder())) { runs, w ->
            if (w.length == 1) runs.last().append(w) else runs.add(StringBuilder())
            runs
        }.map { it.toString() }
        val own = extra.lowercase().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return (words + joined).none { it in blocked || it.trimEnd('s') in blocked } && own.none { it in text.lowercase() }
    }

    fun hasLink(text: String) = link.containsMatchIn(text)

    /** Room key derived from the password, so the password itself is never sent. */
    fun accessKey(code: String, password: String): String =
        if (password.isEmpty()) "" else MessageDigest.getInstance("SHA-256")
            .digest("cadence-room:${code.uppercase()}:$password".toByteArray())
            .joinToString("") { "%02x".format(it) }.take(24)

    /** The name sent to the relay, with a short password proof after a separator. */
    fun doorName(display: String, code: String, password: String): String =
        display.take(24) + if (password.isEmpty()) "" else "~" + accessKey(code, password).take(10)

    fun displayName(wire: String) = wire.substringBefore('~').trim().ifBlank { "Listener" }

    fun proofMatches(wire: String, code: String, password: String) =
        password.isEmpty() || wire.substringAfter('~', "") == accessKey(code, password).take(10)

    fun guestId(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return "Guest-" + (1..5).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
    }
}
