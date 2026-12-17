package com.novaai.app.core

/**
 * v8: keputusan desain murni (tanpa Android) agar bisa diuji unit test.
 * Tema gelap AMOLED adalah bawaan; pilihan eksplisit pengguna selalu menang,
 * dan "Ikut HP" hanya berlaku bila pengguna benar-benar memilihnya.
 */
object JoviMateDesign {
    const val AMOLED_BACKGROUND = 0xFF050508L
    const val GLASS_BLUE = 0xFF3B82F6L
    const val GLASS_VIOLET = 0xFF8B5CF6L

    /**
     * @return true = gelap, false = terang, null = ikut HP.
     * Belum pernah memilih (tidak ada kunci gelap dan tidak memilih ikut HP)
     * berarti gelap AMOLED bawaan.
     */
    fun darkModePref(hasDarkKey: Boolean, darkValue: Boolean, followSystem: Boolean): Boolean? = when {
        hasDarkKey -> darkValue
        followSystem -> null
        else -> true
    }

    fun resolveDark(pref: Boolean?, systemDark: Boolean): Boolean = pref ?: systemDark
}
