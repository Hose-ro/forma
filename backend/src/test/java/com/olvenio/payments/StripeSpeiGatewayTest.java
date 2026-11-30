package com.olvenio.payments;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.olvenio.payments.application.PaymentVerificationService;
import com.olvenio.payments.application.port.CheckoutBuyer;
import com.olvenio.payments.application.port.ProviderCharge;
import com.olvenio.payments.domain.*;
import com.olvenio.payments.infrastructure.PaymentProperties;
import com.olvenio.payments.infrastructure.stripe.*;
import com.olvenio.shared.domain.ConflictException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class StripeSpeiGatewayTest {
    private final ObjectMapper json = new ObjectMapper();
    private final StripeClient client = mock(StripeClient.class);
    private final StripeProperties config = new StripeProperties("sk_test_0123456789abcdef", "whsec_0123456789abcdef", "test");
    private final PaymentProperties urls = new PaymentProperties(null, null, "test", null, "https://front.example/", "https://api.example");
    private final StripeSpeiGateway gateway = new StripeSpeiGateway(client, config, new StripeSpeiProperties(true), urls);
    private final Instant now = Instant.now();
    private final Payment payment = new Payment(UUID.randomUUID(), UUID.randomUUID(), "STRIPE_SPEI", null, "cs_test_abc",
            PaymentStatus.PENDING, new BigDecimal("1234.5000"), "MXN", null, now, null, null);
    private final CheckoutBuyer buyer = new CheckoutBuyer("Ana López", "ana@example.com", "5512345678");

    private ObjectNode session() {
        ObjectNode s = json.createObjectNode();
        s.put("id", "cs_test_abc"); s.put("status", "open"); s.put("client_reference_id", payment.id().toString());
        s.put("livemode", false); s.put("currency", "mxn"); s.put("amount_total", 123450);
        s.put("url", "https://checkout.stripe.com/c/pay/cs_test_abc#fid");
        return s;
    }
    private ObjectNode customer() {
        ObjectNode c = json.createObjectNode();
        c.put("id", "cus_Abc123"); c.put("livemode", false);
        c.putObject("metadata").put("order_id", payment.orderId().toString());
        return c;
    }

    @Test void offeredOnlyWhenStripeIsConfiguredAndSpeiIsTurnedOn() {
        assertThat(gateway.provider()).isEqualTo(PaymentProvider.STRIPE_SPEI);
        assertThat(gateway.enabled()).isTrue();
        assertThat(new StripeSpeiGateway(client, config, new StripeSpeiProperties(false), urls).enabled()).isFalse();
        assertThat(new StripeSpeiGateway(client, new StripeProperties("", "", "test"), new StripeSpeiProperties(true), urls).enabled()).isFalse();
    }

    @Test @SuppressWarnings("unchecked") void createsOneCustomerPerOrderAndABankTransferSession() {
        when(client.createCustomer(any(), anyString())).thenReturn(customer());
        when(client.createSession(any(), anyString())).thenReturn(session());
        Instant reservation = now.plus(Duration.ofHours(2));
        assertThat(gateway.create(payment, reservation, buyer).id()).isEqualTo("cs_test_abc");

        ArgumentCaptor<Map<String, String>> customer = ArgumentCaptor.forClass(Map.class);
        verify(client).createCustomer(customer.capture(), eq("olvenio-spei-customer-" + payment.orderId()));
        // Only what Stripe needs to send instructions and return stray funds: never the phone.
        assertThat(customer.getValue()).containsOnlyKeys("name", "email", "metadata[order_id]")
            .containsEntry("email", "ana@example.com").containsEntry("name", "Ana López");

        ArgumentCaptor<Map<String, String>> form = ArgumentCaptor.forClass(Map.class);
        verify(client).createSession(form.capture(), eq("olvenio-checkout-" + payment.id()));
        assertThat(form.getValue()).containsEntry("customer", "cus_Abc123")
            .containsEntry("payment_method_types[0]", "customer_balance")
            .containsEntry("payment_method_options[customer_balance][funding_type]", "bank_transfer")
            .containsEntry("payment_method_options[customer_balance][bank_transfer][type]", "mx_bank_transfer")
            .containsEntry("payment_intent_data[metadata][payment_id]", payment.id().toString())
            .containsEntry("line_items[0][price_data][unit_amount]", "123450")
            .containsEntry("expires_at", String.valueOf(reservation.getEpochSecond()))
            .doesNotContainKey("payment_method_types[1]");

        // A retry, or another attempt of the same order, sends the same requests: same Customer, same CLABE.
        gateway.create(payment, reservation, buyer);
        verify(client, times(2)).createCustomer(eq(customer.getValue()), eq("olvenio-spei-customer-" + payment.orderId()));
        verify(client, times(2)).createSession(eq(form.getValue()), eq("olvenio-checkout-" + payment.id()));
    }

    @Test void refusesWithoutBuyerOrWithAForeignCustomer() {
        assertThatThrownBy(() -> gateway.create(payment, now.plus(Duration.ofHours(2)))).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> gateway.create(payment, now.plus(Duration.ofHours(2)), new CheckoutBuyer("Ana", " ", null)))
            .isInstanceOf(ConflictException.class);
        verifyNoInteractions(client);

        for (var mutate : List.<java.util.function.Consumer<ObjectNode>>of(
                c -> c.put("id", "acct_123"), c -> c.put("livemode", true),
                c -> ((ObjectNode) c.path("metadata")).put("order_id", UUID.randomUUID().toString()))) {
            ObjectNode c = customer(); mutate.accept(c);
            when(client.createCustomer(any(), anyString())).thenReturn(c);
            assertThatThrownBy(() -> gateway.create(payment, now.plus(Duration.ofHours(2)), buyer)).isInstanceOf(ProviderUnavailableException.class);
        }
        verify(client, never()).createSession(any(), anyString());
    }

    @Test void aReservationTooShortCreatesNothingAtStripe() {
        assertThatThrownBy(() -> gateway.create(payment, now.plus(Duration.ofMinutes(10)), buyer)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(client);
    }

    @Test void chargesAreTaggedAsSpeiSoTheyOnlyVerifySpeiPayments() {
        ObjectNode pi = json.createObjectNode();
        pi.put("id", "pi_123abc"); pi.put("status", "succeeded"); pi.put("amount", 123450); pi.put("currency", "mxn");
        pi.put("livemode", false); pi.putObject("metadata").put("payment_id", payment.id().toString());
        pi.putObject("latest_charge").put("amount_refunded", 0);
        when(client.session("cs_test_abc")).thenReturn(session().put("status", "complete").set("payment_intent", pi));
        when(client.searchPaymentIntents(eq(payment.id()), any())).thenReturn(json.createObjectNode().set("data", json.createArrayNode()));
        when(client.paymentIntent("pi_123abc")).thenReturn(pi);
        List<ProviderCharge> seen = new ArrayList<>();
        gateway.forEachCharge(payment, null, seen::add);
        assertThat(seen).singleElement().satisfies(c -> {
            assertThat(c.provider()).isEqualTo(PaymentProvider.STRIPE_SPEI);
            assertThat(c.status()).isEqualTo(PaymentStatus.APPROVED);
            assertThat(PaymentVerificationService.matches(c, payment)).isTrue();
        });
        var card = new Payment(payment.id(), payment.orderId(), "STRIPE", null, "cs_test_abc", PaymentStatus.PENDING, payment.amount(),
                "MXN", null, now, null, null);
        assertThat(PaymentVerificationService.matches(seen.get(0), card)).isFalse();

        // A CLABE shown and not (fully) paid yet keeps the payment pending.
        pi.put("status", "requires_action");
        assertThat(StripeCheckoutGateway.toCharge(PaymentProvider.STRIPE_SPEI, pi, now, false).status()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test void closeCancelsAnUnpaidTransferIntent() {
        ObjectNode pi = json.createObjectNode();
        pi.put("id", "pi_123abc"); pi.put("status", "requires_action");
        when(client.session("cs_test_abc")).thenReturn(session().put("status", "complete").set("payment_intent", pi));
        gateway.close(payment);
        verify(client, never()).expireSession(any());
        verify(client).cancelPaymentIntent("pi_123abc");
    }
}
