package org.resume.paymentservice.card;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.exception.AlreadyExistsException;
import org.resume.paymentservice.exception.NotFoundException;
import org.resume.paymentservice.model.dto.data.SavedCardData;
import org.resume.paymentservice.model.entity.SavedCard;
import org.resume.paymentservice.model.entity.User;
import org.resume.paymentservice.repository.SavedCardRepository;
import org.resume.paymentservice.service.card.SavedCardService;
import org.resume.paymentservice.service.payment.StripeService;
import org.resume.paymentservice.service.subscription.SubscriptionService;
import org.resume.paymentservice.service.user.UserService;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.instancio.Select.field;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SavedCardService - операции управления сохранёнными картами")
class SavedCardServiceTest {

    private static final String PAYMENT_METHOD_ID = "pm_test_123";
    private static final String STRIPE_CUSTOMER_ID = "cus_test_456";

    @Mock
    private SavedCardRepository savedCardRepository;

    @Mock
    private UserService userService;

    @Mock
    private StripeService stripeService;

    @Mock
    private SubscriptionService subscriptionService;

    @InjectMocks
    private SavedCardService savedCardService;

    private User user;
    private SavedCard card;

    @BeforeEach
    void setUp() {
        user = Instancio.of(User.class)
                .set(field(User::getStripeCustomerId), STRIPE_CUSTOMER_ID)
                .create();

        card = Instancio.of(SavedCard.class)
                .set(field(SavedCard::getUser), user)
                .set(field(SavedCard::getStripePaymentMethodId), PAYMENT_METHOD_ID)
                .set(field(SavedCard::isDefaultCard), false)
                .create();
    }

    @Test
    @DisplayName("Сохраняет данные карты для существующего клиента Stripe")
    void addCard_shouldSaveCard_whenStripeCustomerExists() {
        // given
        SavedCardData cardData = new SavedCardData(PAYMENT_METHOD_ID, "4242", "visa", (short) 12, (short) 26);

        when(savedCardRepository.existsByStripePaymentMethodIdAndUser(PAYMENT_METHOD_ID, user)).thenReturn(false);
        when(stripeService.addPaymentMethod(STRIPE_CUSTOMER_ID, PAYMENT_METHOD_ID)).thenReturn(cardData);

        // when
        SavedCard result = savedCardService.addCard(user, PAYMENT_METHOD_ID);

        // then
        assertThat(result.getLast4()).isEqualTo("4242");
        assertThat(result.getBrand()).isEqualTo("visa");
        assertThat(result.getUser()).isEqualTo(user);
        verify(savedCardRepository).save(result);
    }

    @Test
    @DisplayName("Сохраняет ID нового клиента Stripe до привязки карты")
    void addCard_shouldCreateStripeCustomer_whenCustomerIdIsMissing() {
        // given
        SavedCardData cardData = new SavedCardData(PAYMENT_METHOD_ID, "4242", "visa", (short) 12, (short) 26);

        user = Instancio.of(User.class)
                .set(field(User::getStripeCustomerId), null)
                .create();

        when(savedCardRepository.existsByStripePaymentMethodIdAndUser(PAYMENT_METHOD_ID, user)).thenReturn(false);
        when(stripeService.createCustomer(any(), any())).thenReturn(STRIPE_CUSTOMER_ID);
        when(stripeService.addPaymentMethod(STRIPE_CUSTOMER_ID, PAYMENT_METHOD_ID)).thenReturn(cardData);

        // when
        savedCardService.addCard(user, PAYMENT_METHOD_ID);

        // then
        InOrder stripeSetup = inOrder(stripeService, userService);
        stripeSetup.verify(stripeService).createCustomer(any(), any());
        stripeSetup.verify(userService).updateStripeCustomerId(user, STRIPE_CUSTOMER_ID);
        stripeSetup.verify(stripeService).addPaymentMethod(STRIPE_CUSTOMER_ID, PAYMENT_METHOD_ID);
    }

    @Test
    @DisplayName("Отклоняет повторное добавление карты до вызова Stripe")
    void addCard_shouldRejectDuplicate_whenCardAlreadyExists() {
        // given
        when(savedCardRepository.existsByStripePaymentMethodIdAndUser(PAYMENT_METHOD_ID, user)).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> savedCardService.addCard(user, PAYMENT_METHOD_ID))
                .isInstanceOf(AlreadyExistsException.class);

        verify(stripeService, never()).addPaymentMethod(any(), any());
    }

    @Test
    @DisplayName("Возвращает сохранённые карты пользователя")
    void getUserCards_shouldReturnCards_whenUserHasSavedCards() {
        // given
        when(savedCardRepository.findAllByUser(user)).thenReturn(List.of(card));

        // when
        List<SavedCard> result = savedCardService.getUserCards(user);

        // then
        assertThat(result).hasSize(1).contains(card);
    }

    @Test
    @DisplayName("Отвязывает карту в Stripe и удаляет её из БД, если она не связана с подпиской")
    void removeCard_shouldDetachAndDeleteCard_whenNoSubscriptionReferencesIt() {
        // given
        when(savedCardRepository.findByIdAndUser(card.getId(), user)).thenReturn(Optional.of(card));
        when(subscriptionService.hasSubscriptionByCard(card.getId())).thenReturn(false);

        // when
        savedCardService.removeCard(user, card.getId());

        // then
        verify(stripeService).removePaymentMethod(card.getStripePaymentMethodId());
        verify(savedCardRepository).delete(card);
    }

    @Test
    @DisplayName("Запрещает удаление карты, если на неё ссылается подписка")
    void removeCard_shouldRejectDeletion_whenSubscriptionReferencesCard() {
        // given
        when(savedCardRepository.findByIdAndUser(card.getId(), user)).thenReturn(Optional.of(card));
        when(subscriptionService.hasSubscriptionByCard(card.getId())).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> savedCardService.removeCard(user, card.getId()))
                .isInstanceOf(AlreadyExistsException.class);

        verify(stripeService, never()).removePaymentMethod(any());
        verify(savedCardRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Сбрасывает прежнюю карту по умолчанию и устанавливает новую")
    void setDefaultCard_shouldReplaceDefault_whenCardBelongsToUser() {
        // given
        when(savedCardRepository.findByIdAndUser(card.getId(), user)).thenReturn(Optional.of(card));

        // when
        SavedCard result = savedCardService.setDefaultCard(user, card.getId());

        // then
        assertThat(result.isDefaultCard()).isTrue();
        verify(savedCardRepository).resetDefaultCard(user);
        verify(savedCardRepository).setDefaultCard(card.getId(), user);
    }

    @Test
    @DisplayName("Возвращает карту, принадлежащую пользователю")
    void getCardByIdAndUser_shouldReturnCard_whenCardBelongsToUser() {
        // given
        when(savedCardRepository.findByIdAndUser(card.getId(), user)).thenReturn(Optional.of(card));

        // when
        SavedCard result = savedCardService.getCardByIdAndUser(card.getId(), user);

        // then
        assertThat(result).isEqualTo(card);
    }

    @Test
    @DisplayName("Возвращает ошибку, если карта пользователя не найдена")
    void getCardByIdAndUser_shouldThrowNotFound_whenNoCardMatches() {
        // given
        when(savedCardRepository.findByIdAndUser(card.getId(), user)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> savedCardService.getCardByIdAndUser(card.getId(), user))
                .isInstanceOf(NotFoundException.class);
    }
}
