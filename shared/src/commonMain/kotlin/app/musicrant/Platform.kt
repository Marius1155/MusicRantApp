package app.musicrant

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform