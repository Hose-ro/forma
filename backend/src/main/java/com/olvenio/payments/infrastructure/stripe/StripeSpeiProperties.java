package com.olvenio.payments.infrastructure.stripe;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SPEI through the Stripe account in {@link StripeProperties}. Off by default: turn it on only after enabling
 * Bank transfers in the Stripe Dashboard, or every SPEI checkout would fail at creation.
 */
@ConfigurationProperties("app.payments.stripe-spei")
public record StripeSpeiProperties(boolean enabled) {}
