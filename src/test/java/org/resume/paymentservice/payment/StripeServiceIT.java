package org.resume.paymentservice.payment;

import com.stripe.model.PaymentIntent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.resume.paymentservice.BaseIntegrationTest;
import org.resume.paymentservice.exception.StripePaymentException;
import org.resume.paymentservice.model.dto.data.BillingChargeData;
import org.resume.paymentservice.model.dto.data.SavedCardData;
import org.resume.paymentservice.model.dto.request.CreatePaymentRequest;
import org.resume.paymentservice.model.dto.response.PaymentResponse;
import org.resume.paymentservice.model.enums.Currency;
import org.resume.paymentservice.model.enums.RefundReason;
import org.resume.paymentservice.service.payment.StripeService;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripeServiceIT extends BaseIntegrationTest {

    private static final String PATH_PAYMENT_INTENTS = "/v1/payment_intents";
    private static final String PATH_PAYMENT_INTENT_BY_ID = "/v1/payment_intents/pi_test_001";
    private static final String PATH_PAYMENT_INTENT_CONFIRM = "/v1/payment_intents/pi_test_001/confirm";
    private static final String PATH_REFUNDS = "/v1/refunds";
    private static final String PATH_CUSTOMERS = "/v1/customers";
    private static final String PATH_PAYMENT_METHOD_BY_ID = "/v1/payment_methods/pm_test_001";
    private static final String PATH_PAYMENT_METHOD_ATTACH = "/v1/payment_methods/pm_test_001/attach";
    private static final String PATH_PAYMENT_METHOD_DETACH = "/v1/payment_methods/pm_test_001/detach";

    private static final String PAYMENT_INTENT_ID = "pi_test_001";
    private static final String PAYMENT_METHOD_ID = "pm_test_001";
    private static final String CUSTOMER_ID = "cus_test_001";
    private static final String BILLING_INTENT_ID = "pi_billing_001";

    @Autowired
    private StripeService stripeService;

    @BeforeEach
    void setUp() {
        wireMock.resetAll();
    }

    @Test
    @DisplayName("Stripe создаёт платёж")
    void createStripePayment_shouldReturnPayment_whenStripeSucceeds() {
        // given
        StubFactory.stubPost(PATH_PAYMENT_INTENTS, 200, "stripe/payment_intent/created.json");

        CreatePaymentRequest request = new CreatePaymentRequest(
                new BigDecimal("9.99"), Currency.USD, "https://example.com/return", "Test payment"
        );
        // when
        PaymentResponse response = stripeService.createStripePayment(request, CUSTOMER_ID);

        // then
        assertThat(response.getId()).isEqualTo(PAYMENT_INTENT_ID);
        assertThat(response.getStatus()).isEqualTo("requires_payment_method");
        assertThat(response.getAmount()).isEqualTo(999L);
        assertThat(response.getCurrency()).isEqualTo("usd");
        assertThat(response.getClientSecret()).isEqualTo("pi_test_001_secret");
    }

    @Test
    @DisplayName("Преобразует ошибку Stripe при создании платежа в StripePaymentException")
    void createStripePayment_shouldThrowStripePaymentException_whenStripeReturnsError() {
        // given
        StubFactory.stubPost(PATH_PAYMENT_INTENTS, 402, "stripe/error/card_declined.json");

        CreatePaymentRequest request = new CreatePaymentRequest(
                new BigDecimal("9.99"), Currency.USD, "https://example.com/return", "Test payment"
        );

        // when / then
        assertThatThrownBy(() -> stripeService.createStripePayment(request, CUSTOMER_ID))
                .isInstanceOf(StripePaymentException.class);
    }

    @Test
    @DisplayName("Stripe создаёт возврат с ключом идемпотентности")
    void createRefund_shouldReturnRefundId_whenStripeSucceeds() {
        // given
        StubFactory.stubPost(PATH_REFUNDS, 200, "stripe/refund/succeeded.json");

        // when
        String refundId = stripeService.createRefund(PAYMENT_INTENT_ID, RefundReason.DUPLICATE, 1L);

        // then
        assertThat(refundId).isEqualTo("re_test_001");
        verify(postRequestedFor(urlEqualTo(PATH_REFUNDS))
                .withHeader("Idempotency-Key", equalTo("refund_1")));
    }

    @Test
    @DisplayName("Преобразует ошибку Stripe при создании возврата в StripePaymentException")
    void createRefund_shouldThrowStripePaymentException_whenStripeReturnsError() {
        // given
        StubFactory.stubPost(PATH_REFUNDS, 400, "stripe/error/already_refunded.json");

        // when / then
        assertThatThrownBy(() -> stripeService.createRefund(PAYMENT_INTENT_ID, RefundReason.DUPLICATE, 1L))
                .isInstanceOf(StripePaymentException.class);
    }

    @Test
    @DisplayName("Stripe создаёт клиента")
    void createCustomer_shouldReturnCustomerId_whenStripeSucceeds() {
        // given
        StubFactory.stubPost(PATH_CUSTOMERS, 200, "stripe/customer/created.json");

        // when
        String customerId = stripeService.createCustomer("Иван Иванов", "+79001234567");

        // then
        assertThat(customerId).isEqualTo(CUSTOMER_ID);
    }

    @Test
    @DisplayName("Преобразует ошибку Stripe при создании клиента в StripePaymentException")
    void createCustomer_shouldThrowStripePaymentException_whenStripeReturnsError() {
        // given
        StubFactory.stubPost(PATH_CUSTOMERS, 500, "stripe/error/api_error.json");

        // when / then
        assertThatThrownBy(() -> stripeService.createCustomer("Иван Иванов", "+79001234567"))
                .isInstanceOf(StripePaymentException.class);
    }

    @Test
    @DisplayName("Stripe привязывает карту")
    void addPaymentMethod_shouldReturnCardData_whenStripeSucceeds() {
        // given
        StubFactory.stubGet(PATH_PAYMENT_METHOD_BY_ID, 200, "stripe/payment_method/card.json");
        StubFactory.stubPost(PATH_PAYMENT_METHOD_ATTACH, 200, "stripe/payment_method/card.json");

        // when
        SavedCardData result = stripeService.addPaymentMethod(CUSTOMER_ID, PAYMENT_METHOD_ID);

        // then
        assertThat(result.stripePaymentMethodId()).isEqualTo(PAYMENT_METHOD_ID);
        assertThat(result.last4()).isEqualTo("4242");
        assertThat(result.brand()).isEqualTo("visa");
        assertThat(result.expMonth()).isEqualTo((short) 12);
        assertThat(result.expYear()).isEqualTo((short) 2027);
    }

    @Test
    @DisplayName("Преобразует ошибку Stripe при привязке карты в StripePaymentException")
    void addPaymentMethod_shouldThrowStripePaymentException_whenStripeReturnsError() {
        // given
        StubFactory.stubGet(PATH_PAYMENT_METHOD_BY_ID, 404, "stripe/error/not_found_payment_method.json");

        // when / then
        assertThatThrownBy(() -> stripeService.addPaymentMethod(CUSTOMER_ID, PAYMENT_METHOD_ID))
                .isInstanceOf(StripePaymentException.class);
    }

    @Test
    @DisplayName("Stripe отвязывает карту")
    void removePaymentMethod_shouldDetachCard_whenStripeSucceeds() {
        // given
        StubFactory.stubGet(PATH_PAYMENT_METHOD_BY_ID, 200, "stripe/payment_method/card.json");
        StubFactory.stubPost(PATH_PAYMENT_METHOD_DETACH, 200, "stripe/payment_method/card.json");

        // when
        stripeService.removePaymentMethod(PAYMENT_METHOD_ID);

        // then
        verify(postRequestedFor(urlEqualTo(PATH_PAYMENT_METHOD_DETACH)));
    }

    @Test
    @DisplayName("Преобразует ошибку Stripe при отвязке карты в StripePaymentException")
    void removePaymentMethod_shouldThrowStripePaymentException_whenStripeReturnsError() {
        // given
        StubFactory.stubGet(PATH_PAYMENT_METHOD_BY_ID, 404, "stripe/error/not_found_payment_method.json");

        // when / then
        assertThatThrownBy(() -> stripeService.removePaymentMethod(PAYMENT_METHOD_ID))
                .isInstanceOf(StripePaymentException.class);
    }

    @Test
    @DisplayName("Stripe выполняет списание сохранённой картой")
    void chargeWithSavedCard_shouldReturnPaymentIntent_whenStripeSucceeds() {
        // given
        StubFactory.stubPost(PATH_PAYMENT_INTENTS, 200, "stripe/payment_intent/billing_succeeded.json");

        // when
        PaymentIntent result = stripeService.chargeWithSavedCard(billingCharge());

        // then
        assertThat(result.getId()).isEqualTo(BILLING_INTENT_ID);
        assertThat(result.getStatus()).isEqualTo("succeeded");
    }

    @Test
    @DisplayName("Преобразует ошибку Stripe при списании в StripePaymentException")
    void chargeWithSavedCard_shouldThrowStripePaymentException_whenStripeReturnsError() {
        // given
        StubFactory.stubPost(PATH_PAYMENT_INTENTS, 402, "stripe/error/card_declined.json");

        // when / then
        assertThatThrownBy(() -> stripeService.chargeWithSavedCard(billingCharge()))
                .isInstanceOf(StripePaymentException.class);
    }

    @Test
    @DisplayName("Stripe возвращает статус платежа")
    void getPaymentStatus_shouldReturnStatus_whenStripeSucceeds() {
        // given
        StubFactory.stubGet(PATH_PAYMENT_INTENT_BY_ID, 200, "stripe/payment_intent/succeeded.json");

        // when
        PaymentResponse response = stripeService.getPaymentStatus(PAYMENT_INTENT_ID);

        // then
        assertThat(response.getId()).isEqualTo(PAYMENT_INTENT_ID);
        assertThat(response.getStatus()).isEqualTo("succeeded");
    }

    @Test
    @DisplayName("Преобразует ошибку Stripe при получении статуса в StripePaymentException")
    void getPaymentStatus_shouldThrowStripePaymentException_whenStripeReturnsError() {
        // given
        StubFactory.stubGet(PATH_PAYMENT_INTENT_BY_ID, 404, "stripe/error/not_found_payment_intent.json");

        // when / then
        assertThatThrownBy(() -> stripeService.getPaymentStatus(PAYMENT_INTENT_ID))
                .isInstanceOf(StripePaymentException.class);
    }

    @Test
    @DisplayName("Stripe подтверждает платёж")
    void confirmPayment_shouldReturnConfirmedPayment_whenStripeSucceeds() {
        // given
        StubFactory.stubGet(PATH_PAYMENT_INTENT_BY_ID, 200, "stripe/payment_intent/requires_confirmation.json");
        StubFactory.stubPost(PATH_PAYMENT_INTENT_CONFIRM, 200, "stripe/payment_intent/confirmed.json");

        // when
        PaymentResponse response = stripeService.confirmPayment(
                PAYMENT_INTENT_ID, PAYMENT_METHOD_ID, "https://example.com/return"
        );

        // then
        assertThat(response.getId()).isEqualTo(PAYMENT_INTENT_ID);
        assertThat(response.getStatus()).isEqualTo("succeeded");
    }

    @Test
    @DisplayName("Преобразует ошибку Stripe при подтверждении платежа в StripePaymentException")
    void confirmPayment_shouldThrowStripePaymentException_whenStripeReturnsError() {
        // given
        StubFactory.stubGet(PATH_PAYMENT_INTENT_BY_ID, 404, "stripe/error/not_found_payment_intent.json");

        // when / then
        assertThatThrownBy(() -> stripeService.confirmPayment(
                PAYMENT_INTENT_ID, PAYMENT_METHOD_ID, "https://example.com/return"
        )).isInstanceOf(StripePaymentException.class);
    }

    private BillingChargeData billingCharge() {
        return BillingChargeData.builder()
                .amount(new BigDecimal("9.99"))
                .currency(Currency.USD)
                .customerId(CUSTOMER_ID)
                .paymentMethodId(PAYMENT_METHOD_ID)
                .description("BASIC")
                .subscriptionId(1L)
                .idempotencyKey("sub_1_2026-01-01T00:00")
                .build();
    }
}
