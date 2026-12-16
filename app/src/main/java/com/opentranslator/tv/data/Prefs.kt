package com.opentranslator.tv.data

import android.content.Context
import android.content.SharedPreferences

/** إعدادات التطبيق (لغة المصدر/الهدف، المحرك، رابط LibreTranslate). */
object Prefs {
    private const val FILE = "open_translator_prefs"

    const val K_SRC = "src_lang"
    const val K_DST = "dst_lang"
    const val K_MODE = "engine_mode"
    const val K_LIBRE = "libre_url"
    const val K_EPG = "epg_url"
    const val K_LAST_LANG = "last_lang"
    // ===== إعدادات سيرفر التراجم الخاص =====
    const val K_SERVER_URL = "myserver_url"
    const val K_SERVER_USER = "myserver_user"
    const val K_SERVER_PASS = "myserver_pass"

    const val DEFAULT_SRC = "en"
    const val DEFAULT_DST = "ar"
    const val DEFAULT_MODE = "OFFLINE_FIRST"
    const val DEFAULT_LIBRE = "https://libretranslate.com/translate"
    const val DEFAULT_EPG = "https://iptv-epg.org/files/guide.xml"
    const val DEFAULT_SERVER_URL = "https://srt-translation-server.onrender.com"

    fun sp(ctx: Context): SharedPreferences = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun src(ctx: Context): String = sp(ctx).getString(K_SRC, DEFAULT_SRC) ?: DEFAULT_SRC
    fun dst(ctx: Context): String = sp(ctx).getString(K_DST, DEFAULT_DST) ?: DEFAULT_DST
    fun mode(ctx: Context): String = sp(ctx).getString(K_MODE, DEFAULT_MODE) ?: DEFAULT_MODE
    fun libre(ctx: Context): String = sp(ctx).getString(K_LIBRE, DEFAULT_LIBRE) ?: DEFAULT_LIBRE
    fun epg(ctx: Context): String = sp(ctx).getString(K_EPG, DEFAULT_EPG) ?: DEFAULT_EPG
    fun lastLang(ctx: Context): String = sp(ctx).getString(K_LAST_LANG, "en") ?: "en"

    // ===== بيانات سيرفر التراجم الخاص (تُدخَل من الإعدادات وتُحفظ على الجهاز) =====
    fun serverUrl(ctx: Context): String =
        sp(ctx).getString(K_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
    fun serverUser(ctx: Context): String =
        sp(ctx).getString(K_SERVER_USER, "") ?: ""
    fun serverPass(ctx: Context): String =
        sp(ctx).getString(K_SERVER_PASS, "") ?: ""

    fun put(ctx: Context, key: String, value: String) {
        sp(ctx).edit().putString(key, value).apply()
    }
}
