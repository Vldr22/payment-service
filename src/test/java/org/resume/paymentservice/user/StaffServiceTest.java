package org.resume.paymentservice.user;

import org.instancio.Instancio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.exception.AlreadyExistsException;
import org.resume.paymentservice.exception.AuthException;
import org.resume.paymentservice.exception.NotFoundException;
import org.resume.paymentservice.model.entity.Staff;
import org.resume.paymentservice.model.enums.Roles;
import org.resume.paymentservice.repository.StaffRepository;
import org.resume.paymentservice.service.user.StaffService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.instancio.Select.field;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("StaffService - управление сотрудниками и аутентификацией")
class StaffServiceTest {

    private static final String EMAIL = "staff@gmail.com";
    private static final String RAW_PASS = "secret123";
    private static final String ENCODED = "$2a$encoded_password";

    @Mock
    private StaffRepository staffRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private StaffService staffService;

    private Staff staff;

    @BeforeEach
    void setUp() {
        staff = Instancio.of(Staff.class)
                .set(field(Staff::getEmail), EMAIL)
                .set(field(Staff::getPassword), ENCODED)
                .set(field(Staff::isPasswordChangeRequired), false)
                .create();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Находит сотрудника по email")
    void getByEmail_shouldReturnStaff_whenEmailExists() {
        // given
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));

        // when
        Staff result = staffService.getByEmail(EMAIL);

        // then
        assertThat(result).isEqualTo(staff);
    }

    @Test
    @DisplayName("Сообщает об отсутствии сотрудника по email")
    void getByEmail_shouldThrowNotFound_whenEmailIsUnknown() {
        // given
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> staffService.getByEmail(EMAIL))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Создаёт сотрудника с хешем пароля")
    void createEmployee_shouldCreateEmployeeWithEncodedPassword_whenEmailIsFree() {
        // given
        when(staffRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(RAW_PASS)).thenReturn(ENCODED);
        when(staffRepository.save(any(Staff.class))).thenAnswer(inv -> inv.getArgument(0));

        // when
        Staff result = staffService.createEmployee("Иван", "Иванов", "Иванович", EMAIL, RAW_PASS);

        // then
        assertThat(result.getRole()).isEqualTo(Roles.ROLE_EMPLOYEE);
        assertThat(result.getPassword()).isEqualTo(ENCODED);
        verify(passwordEncoder).encode(RAW_PASS);
        verify(staffRepository).save(any(Staff.class));
    }

    @Test
    @DisplayName("Запрещает повторную регистрацию email")
    void createEmployee_shouldRejectCreation_whenEmailIsTaken() {
        // given
        when(staffRepository.existsByEmail(EMAIL)).thenReturn(true);

        // when / then
        assertThatThrownBy(() ->
                staffService.createEmployee("Иван", "Иванов", "Иванович", EMAIL, RAW_PASS)
        ).isInstanceOf(AlreadyExistsException.class);
    }

    @Test
    @DisplayName("Возвращает сотрудника при корректных данных для входа")
    void validateCredentials_shouldReturnStaff_whenCredentialsAreValid() {
        // given
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));
        when(passwordEncoder.matches(RAW_PASS, ENCODED)).thenReturn(true);

        // when
        Staff result = staffService.validateCredentials(EMAIL, RAW_PASS);

        // then
        assertThat(result).isEqualTo(staff);
    }

    @Test
    @DisplayName("Отклоняет вход с неверным паролем")
    void validateCredentials_shouldRejectLogin_whenPasswordIsInvalid() {
        // given
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));
        when(passwordEncoder.matches(RAW_PASS, ENCODED)).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> staffService.validateCredentials(EMAIL, RAW_PASS))
                .isInstanceOf(AuthException.class);
    }

    @Test
    @DisplayName("Требует сменить временный пароль при входе")
    void validateCredentials_shouldRejectLogin_whenPasswordChangeIsRequired() {
        // given
        staff.setPasswordChangeRequired(true);
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));
        when(passwordEncoder.matches(RAW_PASS, ENCODED)).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> staffService.validateCredentials(EMAIL, RAW_PASS))
                .isInstanceOf(AuthException.class);
    }

    @Test
    @DisplayName("Устанавливает первый пароль и снимает признак обязательной смены")
    void setInitialPassword_shouldSetInitialPassword_whenChangeIsRequired() {
        // given
        staff.setPasswordChangeRequired(true);
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));
        when(passwordEncoder.encode(RAW_PASS)).thenReturn(ENCODED);

        // when
        staffService.setInitialPassword(EMAIL, RAW_PASS);

        // then
        verify(staffRepository).updatePassword(EMAIL, ENCODED);
        verify(staffRepository).clearPasswordChangeRequired(EMAIL);
    }

    @Test
    @DisplayName("Отклоняет повторную установку первого пароля")
    void setInitialPassword_shouldRejectChange_whenInitialPasswordIsAlreadySet() {
        // given
        staff.setPasswordChangeRequired(false);
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));

        // when / then
        assertThatThrownBy(() -> staffService.setInitialPassword(EMAIL, RAW_PASS))
                .isInstanceOf(AuthException.class);
    }

    @Test
    @DisplayName("Сохраняет хеш нового пароля")
    void changePassword_shouldStoreEncodedPassword_whenPasswordChanges() {
        // given
        when(passwordEncoder.encode(RAW_PASS)).thenReturn(ENCODED);

        // when
        staffService.changePassword(EMAIL, RAW_PASS);

        // then
        verify(passwordEncoder).encode(RAW_PASS);
        verify(staffRepository).updatePassword(EMAIL, ENCODED);
    }

    @Test
    @DisplayName("Находит текущего сотрудника по email из контекста безопасности")
    void getCurrentStaff_shouldReturnCurrentStaff_whenSecurityContextHasEmail() {
        // given
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(EMAIL, null, List.of())
        );
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));

        // when
        Staff result = staffService.getCurrentStaff();

        // then
        assertThat(result).isEqualTo(staff);
    }

    @Test
    @DisplayName("Подтверждает наличие сотрудника по email")
    void existsByEmail_shouldReturnTrue_whenEmailExists() {
        // given
        when(staffRepository.existsByEmail(EMAIL)).thenReturn(true);

        // when
        boolean result = staffService.existsByEmail(EMAIL);

        // then
        assertThat(result).isTrue();
    }

// validatePassword

    @Test
    @DisplayName("Принимает верный пароль")
    void validatePassword_shouldAcceptPassword_whenPasswordMatches() {
        // given
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));
        when(passwordEncoder.matches(RAW_PASS, ENCODED)).thenReturn(true);

        // when / then
        assertThatNoException().isThrownBy(() -> staffService.validatePassword(EMAIL, RAW_PASS));
        // исключений не должно быть
    }

    @Test
    @DisplayName("Отклоняет неверный пароль")
    void validatePassword_shouldRejectPassword_whenPasswordDoesNotMatch() {
        // given
        when(staffRepository.findByEmail(EMAIL)).thenReturn(Optional.of(staff));
        when(passwordEncoder.matches(RAW_PASS, ENCODED)).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> staffService.validatePassword(EMAIL, RAW_PASS))
                .isInstanceOf(AuthException.class);
    }

}
