package com.trew.dotlook.core

import kotlinx.coroutines.flow.MutableStateFlow

/** What is on screen, as far as overlays need to know. Only names of apps, never content. */
data class Scene(
    val app: String = "",
    /** Password field, permission dialog, payment, bank, system dialog, or an app the owner excluded. */
    val sensitive: Boolean = false,
    val fullscreen: Boolean = false,
    val landscape: Boolean = false,
    val locked: Boolean = false,
    val call: Boolean = false,
) {
    /** Overlays may be visible. */
    val clear get() = !sensitive && !locked && !call
}

/** Kept up to date by the accessibility service. */
object Scenes { val now = MutableStateFlow(Scene()) }

/** Decides which apps are private. Pure, so the rules can be tested. */
object Sensitive {
    val EXCLUDED = pref("excluded_apps", "")

    private val exact = setOf(
        "com.android.permissioncontroller", "com.google.android.permissioncontroller", "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.samsung.android.packageinstaller", "com.samsung.android.permissioncontroller",
        "com.samsung.android.spay", "com.samsung.android.spaymini", "com.samsung.android.samsungpass", "com.samsung.android.samsungpassautofill", "com.samsung.android.authfw",
        "com.google.android.apps.walletnfcrel", "com.google.android.apps.authenticator2", "com.azure.authenticator", "com.android.credentialmanager", "com.android.settings.password",
        "com.samsung.knox.securefolder", "com.android.phone", "com.samsung.android.emergency", "com.sec.android.app.safetyassurance",
        "com.x8bit.bitwarden", "com.agilebits.onepassword", "com.onepassword.android", "com.lastpass.lpandroid", "com.dashlane", "keepass2android.keepass2android", "com.kunzisoft.keepass.free",
        "com.tecnocom.cajaingenieros", "com.imaginbank.app", "com.rsi", "es.openbank.mobile", "com.db.pwcc.dbmobile", "de.number26.android", "com.transferwise.android", "co.uk.getmondo",
    )
    private val words = listOf("bank", "banco", "banca", "caixa", "bbva", "santander", "sabadell", "unicaja", "kutxa", "abanca", "ibercaja", "revolut", "paypal", "bizum", "wallet", "finance.pay", "coinbase", "binance", "payments")

    fun app(pkg: String, excluded: Set<String> = emptySet()): Boolean = pkg in exact || pkg in excluded || words.any { it in pkg.lowercase() }
}
