package com.olvenio.payments.infrastructure.stripe;

import com.fasterxml.jackson.databind.JsonNode;
import com.olvenio.payments.application.port.CheckoutBuyer;
import com.olvenio.payments.application.port.CheckoutSession;
import com.olvenio.payments.domain.Payment;
import com.olvenio.payments.domain.PaymentProvider;
import com.olvenio.payments.domain.ProviderUnavailableException;
import com.olvenio.payments.infrastructure.PaymentProperties;
import com.olvenio.shared.domain.ConflictException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * SPEI bank transfers through Stripe Checkout (customer_balance, mx_bank_transfer). Stripe issues the CLABE per
 * Customer, so we create one Customer per order: every attempt of the order shows the same CLABE, and a transfer
 * to it is applied automatically to the order's open intent. Money that arrives when no intent is open (late,
 * after a switch of method, or in excess) stays in that Customer's Stripe cash balance and must be returned from
 * the Stripe Dashboard; Stripe also emails the buyer and refunds it by itself after 75 days.
 */
@Component
public class StripeSpeiGateway extends StripeCheckoutGateway {
    private final StripeSpeiProperties spei;

    public StripeSpeiGateway(StripeClient client, StripeProperties config, StripeSpeiProperties spei, PaymentProperties urls) {
        super(client, config, urls);
        this.spei = spei;
    }

    public PaymentProvider provider() { return PaymentProvider.STRIPE_SPEI; }
    /** Bank transfers must also be turned on in the Stripe Dashboard; the flag says that was done. */
    public boolean enabled() { return config.enabled() && spei.enabled(); }

    public CheckoutSession create(Payment p, Instant expiresAt) {
        throw new ConflictException("SPEI through Stripe needs the buyer's contact data");
    }

    public CheckoutSession create(Payment p, Instant reservationExpiresAt, CheckoutBuyer buyer) {
        requireConfigured();
        // Validate the window before creating anything at Stripe.
        expiresAt(p, reservationExpiresAt);
        String customer = customer(p, buyer);
        Map<String, String> methods = new LinkedHashMap<>();
        methods.put("customer", customer);
        methods.put("payment_method_types[0]", "customer_balance");
        methods.put("payment_method_options[customer_balance][funding_type]", "bank_transfer");
        methods.put("payment_method_options[customer_balance][bank_transfer][type]", "mx_bank_transfer");
        return createSession(p, reservationExpiresAt, methods);
    }

    /**
     * Same order, same request, same idempotency key: Stripe replays the Customer for 24 h, which covers the
     * reservation. The buyer's name and email let Stripe send transfer instructions and return stray funds.
     */
    private String customer(Payment p, CheckoutBuyer buyer) {
        if (buyer == null || buyer.email() == null || buyer.email().isBlank())
            throw new ConflictException("SPEI through Stripe needs the buyer's email");
        Map<String, String> form = new LinkedHashMap<>();
        if (buyer.name() != null && !buyer.name().isBlank()) form.put("name", buyer.name());
        form.put("email", buyer.email());
        form.put("metadata[order_id]", p.orderId().toString());
        JsonNode created = client.createCustomer(form, "olvenio-spei-customer-" + p.orderId());
        String id = created.path("id").asText();
        if (!id.matches("cus_[A-Za-z0-9]{1,250}") || created.path("livemode").asBoolean() != config.production()
                || !p.orderId().toString().equals(created.path("metadata").path("order_id").asText()))
            throw new ProviderUnavailableException();
        return id;
    }
}
