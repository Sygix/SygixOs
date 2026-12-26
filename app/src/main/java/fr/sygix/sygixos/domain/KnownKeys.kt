/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.domain

class KnownKey(val keyCode: Int, val function: RemoteAction, vararg val brands: String, val ambiguous: Boolean = false)

object KnownKeys {
    private const val GOOGLE = "Google"
    private const val HISENSE = "Hisense"
    private const val JVC = "JVC"
    private const val TCL = "TCL"
    private const val THOMSON = "Thomson"
    private const val XIAOMI = "Xiaomi"

    val sources = RemoteAction.UseTv(TvFunction.SOURCES)
    val liveTv = RemoteAction.UseTv(TvFunction.LIVE_TV)
    private val settings = RemoteAction.UseTv(TvFunction.SETTINGS)
    private val youtube = RemoteAction.OpenApp("com.google.android.youtube.tv")
    private val netflix = RemoteAction.OpenApp("com.netflix.ninja")
    private val primeVideo = RemoteAction.OpenApp("com.amazon.amazonvideo.livingroom")
    private val disneyPlus = RemoteAction.OpenApp("com.disney.disneyplus")
    private val tubi = RemoteAction.OpenApp("com.tubitv")

    private val keys = listOf(
        KnownKey(KeyCodes.NOTIFICATION, settings),
        KnownKey(KeyCodes.SETTINGS, settings),
        KnownKey(4077, settings, TCL),
        KnownKey(KeyCodes.TV_INPUT, sources, TCL, THOMSON, GOOGLE),
        KnownKey(KeyCodes.TV, sources, THOMSON, GOOGLE),
        KnownKey(4001, liveTv, TCL),
        KnownKey(KeyCodes.BUTTON_3, youtube, TCL, THOMSON, HISENSE, JVC),
        KnownKey(KeyCodes.BUTTON_3, youtube, XIAOMI, ambiguous = true),
        KnownKey(4065, youtube, TCL),
        KnownKey(KeyCodes.BUTTON_4, netflix, THOMSON, JVC),
        KnownKey(KeyCodes.BUTTON_6, netflix, XIAOMI, ambiguous = true),
        KnownKey(4062, netflix, TCL),
        KnownKey(KeyCodes.BUTTON_8, primeVideo, THOMSON),
        KnownKey(4099, primeVideo, TCL),
        KnownKey(KeyCodes.BUTTON_7, primeVideo, XIAOMI),
        KnownKey(295, primeVideo, HISENSE),
        KnownKey(1503, primeVideo, HISENSE),
        KnownKey(KeyCodes.BUTTON_6, disneyPlus, THOMSON),
        KnownKey(607, disneyPlus, HISENSE),
        KnownKey(1562, disneyPlus, HISENSE),
        KnownKey(606, tubi, HISENSE),
        KnownKey(1561, tubi, HISENSE),
    )

    val whenHandlerIsGone: Map<Int, RemoteAction> = mapOf(
        KeyCodes.GUIDE to liveTv,
        KeyCodes.TV_INPUT to sources,
        KeyCodes.TV to sources,
    )

    val sourcePanels: Set<String> = setOf("com.tcl.suspension")

    private const val MEDIATEK_SERVICE = "com.mediatek.tv.service"
    private val relays = setOf("com.realtek.globalkeyhandler", "com.realtek.advancesetting")

    val packages: Set<String> = StockHomePackages.toSet() + sourcePanels + relays + MEDIATEK_SERVICE +
        keys.mapNotNull { (it.function as? RemoteAction.OpenApp)?.packageName }

    fun isStockHome(packageName: String): Boolean = packageName in StockHomePackages

    fun isRelay(packageName: String, keyCode: Int): Boolean =
        packageName in relays || (packageName == MEDIATEK_SERVICE && keyCode == KeyCodes.SETTINGS)

    fun forBrand(brand: String, manufacturer: String): Map<Int, KnownKey> = keys
        .filter { key -> key.brands.isEmpty() || key.brands.any { it.equals(brand, true) || it.equals(manufacturer, true) } }
        .associateBy { it.keyCode }
}
