package com.example.funhub_dev;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for the parts of the protocol and card model that do not need
 * an Android runtime.
 */
public class SgwClientTest {

    @Test
    public void computeProofMatchesKnownHmacVector() {
        // HMAC-SHA256(key="admin123", message="admin:abc123")
        assertEquals(
                "d90797a96627f46bf9a35cdac5ae1eb82ee14ddb4329fa810d9af64dec49475a",
                SgwClient.computeProof("admin", "admin123", "abc123"));
    }

    @Test
    public void computeProofDependsOnNonceAndUser() {
        String base = SgwClient.computeProof("admin", "admin123", "nonce-1");
        assertNotEquals(base, SgwClient.computeProof("admin", "admin123", "nonce-2"));
        assertNotEquals(base, SgwClient.computeProof("operator", "admin123", "nonce-1"));
        assertNotEquals(base, SgwClient.computeProof("admin", "wrong-pass", "nonce-1"));
        assertEquals(64, base.length());
    }

    @Test
    public void cardModeLabelsCoverAllModes() {
        assertTrue(PaymentCard.modeLabel(PaymentCard.MODE_TIMER).startsWith("Timer"));
        assertTrue(PaymentCard.modeLabel(PaymentCard.MODE_PULSE_MESSAGE).startsWith("Pulse —"));
        assertTrue(PaymentCard.modeLabel(PaymentCard.MODE_PULSE_COUNT).startsWith("Pulse count"));
        assertEquals(3, PaymentCard.modeLabels().length);
    }

    @Test
    public void cardDetailsUseTheRightFieldsForEachMode() {
        PaymentCard card = new PaymentCard();
        card.amount = 20;
        card.duration = 30;
        card.mode = PaymentCard.MODE_TIMER;
        assertEquals("Relay ON once for 30 seconds", card.details());

        card.mode = PaymentCard.MODE_PULSE_MESSAGE;
        card.pulseWaitSec = 60;
        card.pulseMessage = "Enjoy the game";
        assertEquals("ON 30s, then a 60s message wait · \"Enjoy the game\"", card.details());

        card.mode = PaymentCard.MODE_PULSE_COUNT;
        card.pulseCount = 5;
        card.pulseOnSec = 2;
        card.pulseOffSec = 1;
        assertEquals("5 pulses · ON 2s / OFF 1s", card.details());
    }

    @Test
    public void moneyFormatsWholeAndFractionalAmounts() {
        assertEquals("₹10", PaymentCard.money(10));
        assertEquals("₹10.50", PaymentCard.money(10.5));
    }
}
