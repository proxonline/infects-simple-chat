package com.example.util

enum class StickerPack(val id: String, val label: String) {
    ATELIER("atelier", "Atelier Luxe"),
    EXPRESSIVE("expressive", "Expressive"),
    CELEBRATE("celebrate", "Celebrations"),
    EVERYDAY("everyday", "Everyday"),
}

data class StickerItem(
    val id: String,
    val label: String,
    val pack: StickerPack,
    val emoji: String,
    val subtitle: String,
    val accentHex: Long,
    val bgHex: Long,
)

data class GifPreset(
    val id: String,
    val title: String,
    val caption: String,
    val emoji: String,
    val bg1Hex: Long,
    val bg2Hex: Long,
    val accentHex: Long,
    val category: String,
)

object StickerCatalog {
    val STICKERS: List<StickerItem> = listOf(
        StickerItem("lux-cheers", "Grand Cheers", StickerPack.ATELIER, "🥂", "CHEERS", 0xFFC5A46D, 0xFF1D1912),
        StickerItem("lux-crown", "Royalty", StickerPack.ATELIER, "👑", "FIRST CLASS", 0xFFE6C78B, 0xFF201B13),
        StickerItem("lux-diamond", "Brilliant", StickerPack.ATELIER, "💎", "PURE GEM", 0xFF93C5FD, 0xFF111A24),
        StickerItem("lux-espresso", "Espresso", StickerPack.ATELIER, "☕", "CAFE TIME", 0xFFD4A373, 0xFF1F1610),
        StickerItem("lux-dove", "Serenity", StickerPack.ATELIER, "🕊️", "PEACE", 0xFFE2E8F0, 0xFF161C22),
        StickerItem("lux-spark", "Refined", StickerPack.ATELIER, "✨", "EXQUISITE", 0xFFFDE68A, 0xFF1E1B12),
        StickerItem("lux-note", "Private Note", StickerPack.ATELIER, "✉️", "FOR YOU", 0xFFC5A46D, 0xFF1B1712),
        StickerItem("lux-key", "Encrypted", StickerPack.ATELIER, "🔐", "PRIVATE", 0xFF86EFAC, 0xFF101D17),

        StickerItem("exp-love", "Adore", StickerPack.EXPRESSIVE, "🥰", "SO SWEET", 0xFFFDA4AF, 0xFF27131A),
        StickerItem("exp-lol", "Laughing", StickerPack.EXPRESSIVE, "🤣", "TOO FUNNY", 0xFFFDE047, 0xFF241F0F),
        StickerItem("exp-wow", "Amazed", StickerPack.EXPRESSIVE, "🤩", "AMAZING", 0xFFFCD34D, 0xFF221B0E),
        StickerItem("exp-mind", "Mind Blown", StickerPack.EXPRESSIVE, "🤯", "UNREAL", 0xFFD8B4FE, 0xFF1F1329),
        StickerItem("exp-cool", "Effortless", StickerPack.EXPRESSIVE, "😎", "SMOOTH", 0xFF7DD3FC, 0xFF101B24),
        StickerItem("exp-hug", "Warm Hug", StickerPack.EXPRESSIVE, "🫂", "SENDING HUGS", 0xFFFDBA74, 0xFF241710),
        StickerItem("exp-pray", "Grateful", StickerPack.EXPRESSIVE, "🙏", "THANK YOU", 0xFFC5A46D, 0xFF1D1812),
        StickerItem("exp-clap", "Bravo", StickerPack.EXPRESSIVE, "👏", "WELL DONE", 0xFF93C5FD, 0xFF131A26),

        StickerItem("cel-party", "Confetti", StickerPack.CELEBRATE, "🎉", "CONGRATS!", 0xFFF0ABFC, 0xFF24122B),
        StickerItem("cel-cake", "Birthday", StickerPack.CELEBRATE, "🎂", "HAPPY BDAY", 0xFFFDA4AF, 0xFF27141C),
        StickerItem("cel-trophy", "Champion", StickerPack.CELEBRATE, "🏆", "VICTORY", 0xFFFACC15, 0xFF231D0E),
        StickerItem("cel-rocket", "Launch", StickerPack.CELEBRATE, "🚀", "LIFTOFF!", 0xFF7DD3FC, 0xFF101A26),
        StickerItem("cel-star", "Superstar", StickerPack.CELEBRATE, "🌟", "SHINING", 0xFFFDE047, 0xFF231E0E),
        StickerItem("cel-gift", "Surprise", StickerPack.CELEBRATE, "🎁", "GIFTED", 0xFFFCA5A5, 0xFF261313),

        StickerItem("day-ok", "Approved", StickerPack.EVERYDAY, "👌", "PERFECT", 0xFF86EFAC, 0xFF112119),
        StickerItem("day-thumb", "Thumbs Up", StickerPack.EVERYDAY, "👍", "GOT IT", 0xFF93C5FD, 0xFF121B26),
        StickerItem("day-call", "Call Me", StickerPack.EVERYDAY, "🤙", "RING ME", 0xFFC5A46D, 0xFF1D1811),
        StickerItem("day-clock", "Soon", StickerPack.EVERYDAY, "⏱️", "5 MINS", 0xFFCBD5E1, 0xFF181B20),
        StickerItem("day-home", "Home Safe", StickerPack.EVERYDAY, "🏡", "MADE IT", 0xFF86EFAC, 0xFF121F17),
        StickerItem("day-moon", "Goodnight", StickerPack.EVERYDAY, "🌙", "SLEEP WELL", 0xFFBFDBFE, 0xFF0E1523),
    )

    val GIF_PRESETS: List<GifPreset> = listOf(
        GifPreset("celebrate", "Cheers & Celebrate", "CHEERS!", "🥂", 0xFF1A1610, 0xFF3B2D18, 0xFFE4C284, "celebrate"),
        GifPreset("applause", "Bravo Applause", "BRAVO!", "👏", 0xFF151922, 0xFF2B3548, 0xFF93C5FD, "celebrate"),
        GifPreset("fire", "Pure Fire", "ON FIRE", "🔥", 0xFF23110D, 0xFF512013, 0xFFFDBA74, "reactions"),
        GifPreset("mindblown", "Mind Blown", "WOAH!", "🤯", 0xFF1B1325, 0xFF3B2254, 0xFFD8B4FE, "reactions"),
        GifPreset("laughing", "Cracking Up", "HAHAHA", "😂", 0xFF1F1B10, 0xFF463A17, 0xFFFDE047, "reactions"),
        GifPreset("love", "Sending Love", "LOVE THIS", "❤️", 0xFF261018, 0xFF551D2F, 0xFFFDA4AF, "mood"),
        GifPreset("crown", "Royal Move", "ICONIC", "👑", 0xFF18150E, 0xFF3B3017, 0xFFC5A46D, "celebrate"),
        GifPreset("hundred", "One Hundred", "100%", "💯", 0xFF141B19, 0xFF1E3C34, 0xFF6EE7B7, "reactions"),
        GifPreset("gm", "Good Morning", "MORNING!", "☀️", 0xFF1E1A12, 0xFF4C3B1A, 0xFFFCD34D, "greetings"),
        GifPreset("gn", "Good Night", "NIGHT ✨", "🌙", 0xFF0D1321, 0xFF1D2D44, 0xFFBFDBFE, "greetings"),
        GifPreset("omw", "On My Way", "ON MY WAY", "⚡", 0xFF111A22, 0xFF1C364A, 0xFF7DD3FC, "greetings"),
        GifPreset("coffee", "Coffee Break", "COFFEE?", "☕", 0xFF1D1510, 0xFF3E2A1E, 0xFFE6CCB2, "mood"),
        GifPreset("thinking", "Deep Thought", "HMMM...", "🤔", 0xFF181A1F, 0xFF2D323E, 0xFFCBD5E1, "mood"),
        GifPreset("yes", "Count Me In", "YES!!", "✅", 0xFF0F1F18, 0xFF1A402E, 0xFF86EFAC, "reactions"),
        GifPreset("party", "Party Time", "PARTY!", "🎉", 0xFF221428, 0xFF482256, 0xFFF0ABFC, "celebrate"),
        GifPreset("peace", "Take Care", "PEACE 🕊️", "🕊️", 0xFF141C24, 0xFF243647, 0xFFE0F2FE, "greetings"),
    )

    fun getStickerById(id: String?): StickerItem? =
        if (id.isNullOrBlank()) null else STICKERS.firstOrNull { it.id == id }

    fun getGifPresetById(id: String?): GifPreset? =
        if (id.isNullOrBlank()) null else GIF_PRESETS.firstOrNull { it.id == id }
}
