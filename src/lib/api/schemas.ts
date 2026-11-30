import { z } from 'zod';

export const registrationChallengeSchema = z.object({ challengeId: z.string().uuid() });

// Runtime contracts for the Spring Boot API (null fields are omitted by the backend).
const page = <T extends z.ZodType>(item: T) =>
  z.object({ items: z.array(item), page: z.number(), size: z.number(), totalElements: z.number(), totalPages: z.number() });

export const categorySchema = z.object({
  id: z.string(), slug: z.string(), name: z.string(), description: z.string().nullish(),
  imageUrl: z.string().nullish(), sortOrder: z.number(),
});
export const categoriesSchema = z.array(categorySchema);

const categoryRef = z.object({ slug: z.string(), name: z.string() });
const productBase = {
  id: z.string(), slug: z.string(), name: z.string(), category: categoryRef, price: z.number(),
  compareAtPrice: z.number().nullish(), currency: z.string(), featured: z.boolean(), available: z.boolean(),
  createdAt: z.string(),
};
export const productSummarySchema = z.object({ ...productBase, imageUrl: z.string().nullish(), defaultVariantId: z.string().nullish() });
export const productPageSchema = page(productSummarySchema);
export const favoritesSchema = z.array(productSummarySchema);
const supplierSchema = z.object({
  productUrl: z.string().nullish(), specifications: z.string().nullish(),
  returnPolicyUrl: z.string().nullish(), returnPolicy: z.string().nullish(),
});
export const productDetailSchema = z.object({
  ...productBase, description: z.string().nullish(), material: z.string().nullish(), supplier: supplierSchema.nullish(),
  images: z.array(z.object({ url: z.string(), altText: z.string().nullish() })),
  variants: z.array(z.object({
    id: z.string(), sku: z.string(), name: z.string(), color: z.string().nullish(), price: z.number(),
    compareAtPrice: z.number().nullish(), currency: z.string(), stock: z.number(), available: z.boolean(),
    imageUrl: z.string().nullish(),
  })),
});

export const cartSchema = z.object({
  id: z.string(), currency: z.string(), itemCount: z.number(), subtotal: z.number(), checkoutReady: z.boolean(),
  items: z.array(z.object({
    id: z.string(), variantId: z.string(), productId: z.string(), productSlug: z.string(), productName: z.string(),
    variantName: z.string(), sku: z.string(), imageUrl: z.string().nullish(), unitPrice: z.number(),
    quantity: z.number(), lineTotal: z.number(), stock: z.number(), available: z.boolean(),
  })),
});

export const userSchema = z.object({
  id: z.string(), email: z.string(), firstName: z.string(), lastName: z.string(), phone: z.string().nullish(),
  role: z.enum(['CUSTOMER', 'ADMIN']), createdAt: z.string(), emailVerified: z.boolean().optional(), categoryInterests: z.array(z.string()).default([]),
  googleLinked: z.boolean().default(false),
});

export const googleChallengeSchema = z.object({ clientId: z.string(), nonce: z.string() });
export const googleRegistrationSchema = z.object({
  ticket: z.string(), email: z.string(), firstName: z.string(), lastName: z.string(),
});
export const googleLoginSchema = z.union([
  z.object({ user: userSchema, registration: z.nullish(z.never()) }),
  z.object({ user: z.nullish(z.never()), registration: googleRegistrationSchema }),
]);

const orderStatus = z.enum(['DRAFT', 'PENDING_PAYMENT', 'PAID', 'PAYMENT_REVIEW', 'REFUNDED', 'PARTIALLY_REFUNDED', 'CANCELLED']);
export const savedAddressSchema = z.object({
  id: z.string(), label: z.string().nullish(), recipientName: z.string(), line1: z.string(),
  line2: z.string().nullish(), neighborhood: z.string().nullish(), city: z.string(), state: z.string(),
  postalCode: z.string(), country: z.string(), phone: z.string().nullish(), isDefault: z.boolean(),
});
export const savedAddressesSchema = z.array(savedAddressSchema);
export type SavedAddress = z.infer<typeof savedAddressSchema>;

export const orderSchema = z.object({
  id: z.string(), orderNumber: z.string().nullish(), status: orderStatus, paymentStatus: z.string(),
  customer: z.object({ email: z.string(), firstName: z.string(), lastName: z.string(), phone: z.string().nullish() }),
  shippingAddress: z.object({
    recipientName: z.string(), line1: z.string(), line2: z.string().nullish(), city: z.string(), state: z.string(),
    postalCode: z.string(), country: z.string(), phone: z.string().nullish(), neighborhood: z.string().nullish(),
  }).nullish(),
  currency: z.string(),
  items: z.array(z.object({
    productId: z.string().nullish(), variantId: z.string().nullish(), sku: z.string(), productName: z.string(),
    productSlug: z.string(), variantName: z.string(), imageUrl: z.string().nullish(), unitPrice: z.number(),
    quantity: z.number(), lineTotal: z.number(),
  })),
  subtotal: z.number(), shippingTotal: z.number(), total: z.number(), quoteExpiresAt: z.string(),
  placedAt: z.string().nullish(), cancelledAt: z.string().nullish(), createdAt: z.string(),
  fulfillmentStatus: z.string().nullish(), carrier: z.string().nullish(), trackingNumber: z.string().nullish(), shippedAt: z.string().nullish(),
});
export const orderSummarySchema = z.object({
  id: z.string(), orderNumber: z.string().nullish(), status: orderStatus, email: z.string(), customerName: z.string(),
  currency: z.string(), total: z.number(), itemCount: z.number(), placedAt: z.string().nullish(), createdAt: z.string(), fulfillmentStatus: z.string().nullish(),
});
export const orderPageSchema = page(orderSummarySchema);

export const adminProductSchema = z.object({
  id: z.string(), slug: z.string(), name: z.string(), description: z.string().nullish(), material: z.string().nullish(), supplier: supplierSchema.nullish(),
  categoryId: z.string(), categorySlug: z.string(), status: z.enum(['DRAFT', 'ACTIVE', 'PAUSED', 'ARCHIVED']),
  featured: z.boolean(), available: z.boolean(), price: z.number(), compareAtPrice: z.number().nullish(),
  currency: z.string(), images: z.array(z.object({ url: z.string(), altText: z.string().nullish() })),
  variants: z.array(z.object({
    id: z.string(), sku: z.string(), name: z.string(), color: z.string().nullish(), price: z.number(),
    compareAtPrice: z.number().nullish(), currency: z.string(), stock: z.number(), active: z.boolean(),
    position: z.number(), imageUrl: z.string().nullish(),
  })),
  createdAt: z.string(), updatedAt: z.string(),
});
export const adminProductPageSchema = page(adminProductSchema);
export const deleteResultSchema = z.object({ id: z.string(), outcome: z.enum(['DELETED', 'ARCHIVED']) });
export const dashboardSchema = z.object({
  totalProducts: z.number(), activeProducts: z.number(), registeredOrders: z.number(), pendingOrders: z.number(),
  unitsByCategory: z.array(z.object({ name: z.string(), units: z.number() })),
});
export const csrfSchema = z.object({ headerName: z.string(), token: z.string() });

export const preferenceSchema = z.object({paymentId:z.string(),checkoutUrl:z.url()});
export const paymentProviderSchema = z.enum(['STRIPE_SPEI','CONEKTA','STRIPE','MERCADO_PAGO','PAYPAL']);
export const paymentMethodsSchema = z.array(z.object({provider:paymentProviderSchema}));
export const checkoutSessionSchema = z.object({paymentId:z.string(),provider:paymentProviderSchema,checkoutUrl:z.url()});
export const paymentSchema = z.object({
  id:z.string(),orderId:z.string(),provider:z.string(),status:z.enum(['CREATED','PENDING','IN_PROCESS','APPROVED','REJECTED','CANCELLED','REFUNDED','PARTIALLY_REFUNDED','UNKNOWN']),
  amount:z.number(),currency:z.string(),providerPaymentId:z.string().nullish(),providerPreferenceId:z.string().nullish(),createdAt:z.string(),approvedAt:z.string().nullish(),failureReason:z.string().nullish(),
});
export const adminPaymentsSchema = z.array(z.object({id:z.string(),order_id:z.string(),order_number:z.string(),provider:z.string(),status:z.string(),amount:z.number(),currency:z.string(),created_at:z.string(),provider_payment_id:z.string().nullish(),checkout_closed_at:z.string().nullish()}));
export const adminPaymentSchema = z.object({payment:paymentSchema,
  attempts:z.array(z.object({id:z.string(),provider:z.string(),status:z.string(),amount:z.number(),currency:z.string(),created_at:z.string(),provider_payment_id:z.string().nullish(),provider_preference_id:z.string().nullish(),checkout_closed_at:z.string().nullish(),close_reason:z.enum(['SWITCH','ORDER']).nullish(),provider_closed_at:z.string().nullish(),failure_reason:z.string().nullish()})).default([]),
  events:z.array(z.object({provider:z.string().nullish(),event_type:z.string(),processing_status:z.string(),received_at:z.string(),payload:z.string()}))});

// Home heroes (/home/heroes and /admin/home/heroes). Content is parsed per variant so one bad row
// only drops that hero instead of the whole home page.
const optionalText = z.string().nullish();
const heroTileSchema = z.object({ label: z.string(), title: z.string(), imageUrl: z.string(), alt: optionalText, categorySlug: z.string() });
export const heroContentSchemas = {
  a: z.object({ meta: optionalText, title: z.string(), italic: optionalText, body: optionalText, ctaLabel: z.string(),
    main: heroTileSchema, tiles: z.array(heroTileSchema).length(2) }),
  b: z.object({ title: optionalText, italic: optionalText, body: optionalText }),
  c: z.object({ campaigns: z.array(z.object({ world: z.string(), eyebrow: optionalText, title: z.string(), italic: optionalText,
    body: optionalText, productSlug: z.string() })).min(1) }),
  d: z.object({ title: z.string(), italic: optionalText, moments: z.array(z.object({ id: z.enum(['manana', 'tarde', 'noche']),
    label: z.string(), line: z.string(), imageUrl: z.string(), alt: optionalText, productSlugs: z.array(z.string()).min(1) })).min(1) }),
};
export const heroViewSchema = z.object({ variant: z.enum(['a', 'b', 'c', 'd']), enabled: z.boolean(), content: z.unknown(), updatedAt: z.string().nullish() });
export const heroViewsSchema = z.array(heroViewSchema);
