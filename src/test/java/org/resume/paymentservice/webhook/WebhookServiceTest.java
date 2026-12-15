package org.resume.paymentservice.webhook;

import com.stripe.model.Event;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.exception.NotFoundException;
import org.resume.paymentservice.model.entity.WebhookEvent;
import org.resume.paymentservice.repository.WebhookEventRepository;
import org.resume.paymentservice.service.webhook.WebhookEventHandlerRegistry;
import org.resume.paymentservice.service.webhook.WebhookService;
import org.resume.paymentservice.service.webhook.signature.StripeSignatureVerifier;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("WebhookService - обработка входящих webhook событий от Stripe")
class WebhookServiceTest {

    private static final String PAYLOAD = "stripe_payload";
    private static final String SIGNATURE_HEADER = "stripe_signature_header";
    private static final String EVENT_ID = "evt_test_123";
    private static final String SUPPORTED_TYPE = "payment_intent.succeeded";
    private static final String UNSUPPORTED_TYPE = "customer.created";

    @Mock
    private WebhookEventRepository webhookEventRepository;

    @Mock
    private StripeSignatureVerifier stripeSignatureVerifier;

    @Mock
    private WebhookEventHandlerRegistry webhookEventHandlerRegistry;

    @InjectMocks
    private WebhookService webhookService;

    private Event event;

    @BeforeEach
    void setUp() {
        event = mock(Event.class);
        when(event.getId()).thenReturn(EVENT_ID);
        when(stripeSignatureVerifier.verifyWebhookEventSignature(PAYLOAD, SIGNATURE_HEADER))
                .thenReturn(event);
    }

    @Test
    @DisplayName("Сохраняет и обрабатывает поддерживаемое событие")
    void createWebhookEvent_shouldProcessEvent_whenSignatureAndTypeAreValid() {
        // given
        WebhookEvent webhookEvent = Instancio.create(WebhookEvent.class);

        when(event.getType()).thenReturn(SUPPORTED_TYPE);
        when(webhookEventRepository.existsByEventId(EVENT_ID)).thenReturn(false);
        when(webhookEventRepository.findByEventId(EVENT_ID)).thenReturn(Optional.of(webhookEvent));

        // when
        webhookService.createWebhookEvent(PAYLOAD, SIGNATURE_HEADER);

        // then
        verify(webhookEventHandlerRegistry).dispatch(event);
        verify(webhookEventRepository, times(2)).save(any(WebhookEvent.class));
    }

    @Test
    @DisplayName("Игнорирует событие неподдерживаемого типа")
    void createWebhookEvent_shouldIgnoreEvent_whenTypeIsUnsupported() {
        // given
        when(event.getType()).thenReturn(UNSUPPORTED_TYPE);
        when(webhookEventRepository.existsByEventId(EVENT_ID)).thenReturn(false);

        // when
        webhookService.createWebhookEvent(PAYLOAD, SIGNATURE_HEADER);

        // then
        verify(webhookEventRepository, never()).save(any());
        verify(webhookEventHandlerRegistry, never()).dispatch(any());
    }

    @Test
    @DisplayName("Пропускает повторное событие без повторной обработки")
    void createWebhookEvent_shouldIgnoreEvent_whenAlreadyProcessed() {
        // given
        when(webhookEventRepository.existsByEventId(EVENT_ID)).thenReturn(true);

        // when / then
        assertThatNoException().isThrownBy(() -> webhookService.createWebhookEvent(PAYLOAD, SIGNATURE_HEADER));

        verify(webhookEventHandlerRegistry, never()).dispatch(any());
        verify(webhookEventRepository, never()).save(any());
    }

    @Test
    @DisplayName("Сообщает об отсутствии события при отметке об обработке")
    void createWebhookEvent_shouldThrowNotFound_whenEventIsMissingDuringCompletion() {
        // given
        when(event.getType()).thenReturn(SUPPORTED_TYPE);
        when(webhookEventRepository.existsByEventId(EVENT_ID)).thenReturn(false);
        when(webhookEventRepository.findByEventId(EVENT_ID)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> webhookService.createWebhookEvent(PAYLOAD, SIGNATURE_HEADER))
                .isInstanceOf(NotFoundException.class);

        verify(webhookEventRepository, never()).save(argThat(e -> e != null && e.isProcessed()));
    }
}
