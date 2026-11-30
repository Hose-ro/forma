-- SPEI bank transfers through Stripe are a method of their own, so buyers see and choose them apart from cards.
ALTER TABLE payments DROP CONSTRAINT payments_provider_check;
ALTER TABLE payments ADD CONSTRAINT payments_provider_check
    CHECK (provider IN ('MERCADO_PAGO', 'STRIPE', 'STRIPE_SPEI', 'PAYPAL', 'CONEKTA'));
