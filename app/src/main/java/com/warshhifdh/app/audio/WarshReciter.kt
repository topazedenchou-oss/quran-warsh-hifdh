package com.warshhifdh.app.audio

data class WarshReciter(
    val id: String,
    val nameAr: String,
    val baseUrl: String,
    val isPerSurah: Boolean = false
)

object WarshReciters {
    val all = listOf(
        WarshReciter(
            id = "ibrahim_dosary",
            nameAr = "إبراهيم الدوسري (ورش - بالآية)",
            baseUrl = "https://everyayah.com/data/warsh/warsh_ibrahim_aldosary_128kbps/",
            isPerSurah = false
        ),
        WarshReciter(
            id = "hosary_warsh",
            nameAr = "محمود خليل الحصري (ورش - بالسورة)",
            baseUrl = "https://archive.org/download/Mahmoud_Khalil_Al-Hussary_warsh_MP3_Quran/",
            isPerSurah = true
        ),
        WarshReciter(
            id = "abdulbasit_warsh",
            nameAr = "عبد الباسط عبد الصمد (ورش - بالآية)",
            baseUrl = "https://everyayah.com/data/warsh/warsh_Abdul_Basit_128kbps/",
            isPerSurah = false
        )
    )
}
