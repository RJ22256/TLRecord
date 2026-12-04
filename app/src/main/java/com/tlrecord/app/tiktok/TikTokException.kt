package com.tlrecord.app.tiktok

class TikTokException(message: String, val kind: Kind = Kind.OTHER) : Exception(message) {
    enum class Kind { NOT_FOUND, PRIVATE, AGE_RESTRICTED, BLOCKED, NETWORK, OTHER }
}
