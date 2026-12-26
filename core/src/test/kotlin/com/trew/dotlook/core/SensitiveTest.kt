package com.trew.dotlook.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveTest {
    @Test fun hidesOverBanksPaymentsAndPermissionDialogs() {
        for (p in listOf("com.bbva.bbvacontigo", "es.bancosantander.apps", "es.lacaixa.mobile.android.newwapicon", "com.google.android.permissioncontroller", "com.samsung.android.spay", "com.revolut.revolut", "com.paypal.android.p2pmobile"))
            assertTrue(p, Sensitive.app(p))
    }
    @Test fun leavesNormalAppsAlone() { for (p in listOf("com.whatsapp", "com.android.chrome", "com.trew.dotlook", "com.sec.android.gallery3d")) assertFalse(p, Sensitive.app(p)) }
    @Test fun respectsTheOwnersList() = assertTrue(Sensitive.app("com.whatsapp", setOf("com.whatsapp")))
}
