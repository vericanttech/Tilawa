package com.tilawa.app.audio

/**
 * A recitation streamed ayah by ayah from Quran Foundation (same list and folders as Reciters.swift on iOS).
 * [folder] is where its files are on verses.quran.foundation; each file is named surah and ayah, three digits
 * each. [country] and [style] are catalog keys ("country.egypt", "style.murattal"), null when not shown.
 *
 * A photo is optional: add `res/drawable/reciter_<id>.jpg` (square, at least 400 px) with permission to use it,
 * and the picker shows it in place of the initial.
 */
data class Reciter(
    val id: String,
    val name: String,
    val nameArabic: String,
    val folder: String,
    val country: String,
    val style: String? = null,
) {
    companion object {
        val all = listOf(
            Reciter("alafasy", "Mishary Rashid Alafasy", "مشاري راشد العفاسي", "Alafasy/mp3", "country.kuwait"),
            Reciter("abdulbaset_murattal", "Abdul Basit Abdus-Samad", "عبد الباسط عبد الصمد", "AbdulBaset/Murattal/mp3", "country.egypt", "style.murattal"),
            Reciter("abdulbaset_mujawwad", "Abdul Basit Abdus-Samad", "عبد الباسط عبد الصمد", "AbdulBaset/Mujawwad/mp3", "country.egypt", "style.mujawwad"),
            Reciter("minshawi_murattal", "Muhammad Siddiq al-Minshawi", "محمد صديق المنشاوي", "Minshawi/Murattal/mp3", "country.egypt", "style.murattal"),
            Reciter("minshawi_mujawwad", "Muhammad Siddiq al-Minshawi", "محمد صديق المنشاوي", "Minshawi/Mujawwad/mp3", "country.egypt", "style.mujawwad"),
            Reciter("sudais", "Abdur-Rahman as-Sudais", "عبد الرحمن السديس", "Sudais/mp3", "country.saudi"),
            Reciter("shuraym", "Sa'ud ash-Shuraym", "سعود الشريم", "Shuraym/mp3", "country.saudi"),
            Reciter("shatri", "Abu Bakr al-Shatri", "أبو بكر الشاطري", "Shatri/mp3", "country.saudi"),
            Reciter("rifai", "Hani ar-Rifai", "هاني الرفاعي", "Rifai/mp3", "country.saudi"),
        )
        val default = all.first()

        fun byId(id: String?) = all.firstOrNull { it.id == id } ?: default
    }
}
