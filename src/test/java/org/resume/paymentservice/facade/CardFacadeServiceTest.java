package org.resume.paymentservice.facade;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.model.dto.request.AddCardRequest;
import org.resume.paymentservice.model.dto.response.SavedCardResponse;
import org.resume.paymentservice.model.entity.SavedCard;
import org.resume.paymentservice.model.entity.User;
import org.resume.paymentservice.service.card.SavedCardService;
import org.resume.paymentservice.service.facade.CardFacadeService;
import org.resume.paymentservice.service.user.UserService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CardFacadeService - управление картами клиентов")
class CardFacadeServiceTest {

    @Mock
    private SavedCardService savedCardService;

    @Mock
    private UserService userService;

    @InjectMocks
    private CardFacadeService cardFacadeService;

    private User currentUser;
    private SavedCard card;

    @BeforeEach
    void setUp() {
        currentUser = Instancio.create(User.class);

        card = Instancio.of(SavedCard.class)
                .set(field(SavedCard::getUser), currentUser)
                .set(field(SavedCard::isDefaultCard), false)
                .create();
    }

    @Test
    @DisplayName("Возвращает данные добавленной карты")
    void addCard_shouldReturnSavedCard_whenCardIsAdded() {
        // given
        AddCardRequest request = new AddCardRequest("pm_test_123");

        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(savedCardService.addCard(currentUser, request.paymentMethodId())).thenReturn(card);

        // when
        SavedCardResponse result = cardFacadeService.addCard(request);

        // then
        assertThat(result.id()).isEqualTo(card.getId());
        assertThat(result.last4()).isEqualTo(card.getLast4());
        assertThat(result.brand()).isEqualTo(card.getBrand());
        verify(savedCardService).addCard(currentUser, request.paymentMethodId());
    }

    @Test
    @DisplayName("Возвращает сохранённые карты текущего пользователя")
    void getUserCards_shouldReturnMappedCards_whenUserHasCards() {
        // given
        SavedCard anotherCard = Instancio.of(SavedCard.class)
                .set(field(SavedCard::getUser), currentUser)
                .create();

        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(savedCardService.getUserCards(currentUser)).thenReturn(List.of(card, anotherCard));

        // when
        List<SavedCardResponse> result = cardFacadeService.getUserCards();

        // then
        assertThat(result).hasSize(2);
        assertThat(result.get(0).id()).isEqualTo(card.getId());
        assertThat(result.get(1).id()).isEqualTo(anotherCard.getId());
    }

    @Test
    @DisplayName("Передаёт карту на удаление от имени текущего пользователя")
    void removeCard_shouldDelegateRemoval_whenUserIsAuthenticated() {
        // given
        when(userService.getCurrentUser()).thenReturn(currentUser);

        // when
        cardFacadeService.removeCard(card.getId());

        // then
        verify(savedCardService).removeCard(currentUser, card.getId());
    }

    @Test
    @DisplayName("Возвращает карту, установленную по умолчанию")
    void setDefaultCard_shouldReturnDefaultCard_whenCardIsUpdated() {
        // given
        card.setDefaultCard(true);

        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(savedCardService.setDefaultCard(currentUser, card.getId())).thenReturn(card);

        // when
        SavedCardResponse result = cardFacadeService.setDefaultCard(card.getId());

        // then
        assertThat(result.defaultCard()).isTrue();
        assertThat(result.id()).isEqualTo(card.getId());
        verify(savedCardService).setDefaultCard(currentUser, card.getId());
    }
}
