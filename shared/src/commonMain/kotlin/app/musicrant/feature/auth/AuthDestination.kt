package app.musicrant.feature.auth

/** Screens in the logged-out flow. */
sealed interface AuthDestination {
    data object Login : AuthDestination
    data object Signup : AuthDestination
    data class VerifyEmail(val email: String) : AuthDestination
    data object ForgotPassword : AuthDestination
    data class ResetPassword(val email: String) : AuthDestination
}
