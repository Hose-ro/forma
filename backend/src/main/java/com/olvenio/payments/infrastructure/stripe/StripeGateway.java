package com.olvenio.payments.infrastructure.stripe;

import com.fasterxml.jackson.databind.JsonNode;
import com.olvenio.payments.application.port.CheckoutSession;
import com.olvenio.payments.application.port.ProviderCharge;
import com.olvenio.payments.domain.Payment;
import com.olvenio.payments.domain.PaymentProvider;
import com.olvenio.payments.infrastructure.PaymentProperties;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Stripe Checkout with cards and OXXO. */
@Component
public class StripeGateway extends StripeCheckoutGateway {
    public StripeGateway(StripeClient client, StripeProperties config, PaymentProperties urls) {
        super(client, config, urls);
    }

    public PaymentProvider provider() { return PaymentProvider.STRIPE; }
    public boolean enabled() { return config.enabled(); }

    public CheckoutSession create(Payment p, Instant reservationExpiresAt) {
        Map<String, String> methods = new LinkedHashMap<>();
        methods.put("payment_method_types[0]", "card");
        methods.put("payment_method_types[1]", "oxxo");
        // An OXXO voucher is payable for days after the session closes: keep it as short as Stripe allows.
        methods.put("payment_method_options[oxxo][expires_after_days]", "1");
        return createSession(p, reservationExpiresAt, methods);
    }

    public static ProviderCharge toCharge(JsonNode pi, Instant readAt, boolean production) {
        return toCharge(PaymentProvider.STRIPE, pi, readAt, production);
    }
}
