package com.momentum.app.data.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BankSendersTest {
    @Test
    fun readsTheCodeBetweenPrefixAndSuffix() {
        assertEquals("HDFCBK", BankSenders.senderCode("VM-HDFCBK"))
        assertEquals("HDFCBK", BankSenders.senderCode("AD-HDFCBK-S"))
        assertEquals("SBIUPI", BankSenders.senderCode("jd-sbiupi-t"))
        assertEquals("ICICIB", BankSenders.senderCode("ICICIB"))
        assertEquals("AXISBK", BankSenders.senderCode("VKAXISBK"))
    }

    @Test
    fun matchesKnownBanksOnly() {
        assertEquals("HDFC Bank", BankSenders.match("VM-HDFCBK-S")?.bankName)
        assertEquals("SBI", BankSenders.match("JD-SBIINB")?.bankName)
        assertEquals("Kotak Bank", BankSenders.match("AD-KOTAKB")?.bankName)
        assertEquals("Paytm Payments Bank", BankSenders.match("VM-PAYTMB")?.bankName)
        assertNull(BankSenders.match("VM-SWIGGY"))
        assertNull(BankSenders.match("+919876543210"))
        assertNull(BankSenders.match(""))
        assertNull(BankSenders.match(null))
    }

    @Test
    fun aBankCodeInsideAnotherHeaderDoesNotMatch() {
        // The code must be the whole middle part, not a substring of it.
        assertNull(BankSenders.match("VM-XHDFCBK"))
    }
}
