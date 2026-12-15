package org.resume.paymentservice.webhook;

import com.stripe.model.Event;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.service.webhook.WebhookEventHandlerRegistry;
import org.resume.paymentservice.service.webhook.handler.WebhookEventHandler;

import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("WebhookEventHandlerRegistry - маршрутизация событий по обработчикам")
class WebhookEventHandlerRegistryTest {

    @Test
    @DisplayName("Передаёт событие обработчику указанного типа")
    void dispatch_shouldDelegateEvent_whenMatchingHandlerExists() {
        // given
        WebhookEventHandler handler = mock(WebhookEventHandler.class);
        when(handler.getEventType()).thenReturn("payment_intent.succeeded");

        Event event = mock(Event.class);
        when(event.getType()).thenReturn("payment_intent.succeeded");

        WebhookEventHandlerRegistry registry = new WebhookEventHandlerRegistry(List.of(handler));
        // when
        registry.dispatch(event);

        // then
        verify(handler).handle(event);
    }

    @Test
    @DisplayName("Пропускает событие без подходящего обработчика")
    void dispatch_shouldSkipEvent_whenMatchingHandlerIsMissing() {
        // given
        WebhookEventHandler handler = mock(WebhookEventHandler.class);
        when(handler.getEventType()).thenReturn("payment_intent.succeeded");

        Event event = mock(Event.class);
        when(event.getType()).thenReturn("customer.created");

        WebhookEventHandlerRegistry registry = new WebhookEventHandlerRegistry(List.of(handler));
        // when
        registry.dispatch(event);

        // then
        verify(handler, never()).handle(any());
    }
}
