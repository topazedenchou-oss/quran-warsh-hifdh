package com.warshhifdh.app.audio

data class WarshReciter(
    val id: String,
    val nameAr: String,
    val baseUrl: String,
    val hasAyahTimings: Boolean = false
)

object WarshReciters {
    val hosaryWarsh = WarshReciter(
        id = "hosary_warsh",
        nameAr = "محمود خليل الحصري (ورش)",
        baseUrl = "https://cdn.mp3quran.net/audio/mahmoud-husary/r3/",
        hasAyahTimings = true
    )

    val all = listOf(
        hosaryWarsh,
        WarshReciter(
            id = "ibrahim_dosary",
            nameAr = "إبراهيم الدوسري (ورش)",
            baseUrl = "https://everyayah.com/data/warsh/warsh_ibrahim_aldosary_128kbps/",
            hasAyahTimings = false
        ),
        WarshReciter(
            id = "abdulbasit_warsh",
            nameAr = "عبد الباسط عبد الصمد (ورش)",
            baseUrl = "https://everyayah.com/data/warsh/warsh_Abdul_Basit_128kbps/",
            hasAyahTimings = false
        )
    )
}
