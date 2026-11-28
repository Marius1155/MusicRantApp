package app.musicrant.core

/** Client-side mirrors of the server validation, for instant feedback. The API still backstops. */
object Validators {

    private val USERNAME_RE = Regex("^[A-Za-z0-9_.]+$")
    private const val USERNAME_MIN = 3
    private const val USERNAME_MAX = 30

    // A small set; the server holds the authoritative common-password list.
    private val COMMON_PASSWORDS = setOf(
        "password", "12345678", "123456789", "qwerty123", "password1", "iloveyou",
        "11111111", "abc12345", "1234567890",
    )

    fun emailLooksValid(email: String): Boolean {
        val e = email.trim()
        val at = e.indexOf('@')
        return at > 0 && e.indexOf('.', at) > at + 1 && !e.endsWith(".")
    }

    /** Null when valid, else a short reason. */
    fun usernameError(username: String): String? {
        val u = username.trim()
        if (u.length !in USERNAME_MIN..USERNAME_MAX) return "Username must be 3-30 characters."
        if (!USERNAME_RE.matches(u)) return "Only letters, numbers, '_' and '.'."
        return null
    }

    /** Null when strong enough, else the first failing rule. */
    fun passwordError(password: String): String? {
        if (password.length < 8) return "At least 8 characters."
        if (!password.any { it.isLetter() }) return "Add a letter."
        if (!password.any { it.isDigit() }) return "Add a number."
        if (password.lowercase() in COMMON_PASSWORDS) return "That password is too common."
        return null
    }
}
