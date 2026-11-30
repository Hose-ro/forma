package com.olvenio.payments.domain;

/**
 * Payment methods a checkout can be opened with, each backed by one processor. Names are persisted in
 * payments.provider. Declaration order is the order buyers see, cheapest for the store first: SPEI, card,
 * Mercado Pago, then PayPal.
 */
public enum PaymentProvider {
    STRIPE_SPEI, CONEKTA, STRIPE, MERCADO_PAGO, PAYPAL;

    public static PaymentProvider parse(String value) {
        try { return valueOf(value); }
        catch (RuntimeException e) { throw new com.olvenio.shared.domain.InvalidRequestException("Unknown payment provider"); }
    }
}
