package org.resume.paymentservice.facade;

import jakarta.servlet.http.HttpServletResponse;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.model.dto.request.*;
import org.resume.paymentservice.model.dto.response.ClientResponse;
import org.resume.paymentservice.model.dto.response.EmployeeResponse;
import org.resume.paymentservice.model.dto.response.TokenResponse;
import org.resume.paymentservice.model.entity.Staff;
import org.resume.paymentservice.model.entity.User;
import org.resume.paymentservice.security.JwtBlacklistService;
import org.resume.paymentservice.security.JwtCookieService;
import org.resume.paymentservice.security.JwtService;
import org.resume.paymentservice.service.facade.AuthFacadeService;
import org.resume.paymentservice.service.user.StaffService;
import org.resume.paymentservice.service.user.UserService;
import org.resume.paymentservice.service.verification.VerificationCodeService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthFacadeService - координация аутентификации клиентов и сотрудников")
class AuthFacadeServiceTest {

    private static final String PHONE = "+79001234567";
    private static final String EMAIL = "staff@gmail.com";
    private static final String TOKEN = "jwt_token_test";
    private static final String TOKEN_ID = "token_id_123";
    private static final String CODE = "123456";
    private static final String PASSWORD = "secret123";

    @Mock
    private UserService userService;

    @Mock
    private StaffService staffService;

    @Mock
    private JwtService jwtService;

    @Mock
    private JwtCookieService jwtCookieService;

    @Mock
    private JwtBlacklistService jwtBlacklistService;

    @Mock
    private VerificationCodeService verificationCodeService;

    @Mock
    private HttpServletResponse httpServletResponse;

    @InjectMocks
    private AuthFacadeService authFacadeService;

    private User user;
    private Staff staff;

    @BeforeEach
    void setUp() {
        user = Instancio.of(User.class)
                .set(field(User::getPhone), PHONE)
                .create();

        staff = Instancio.of(Staff.class)
                .set(field(Staff::getEmail), EMAIL)
                .create();
    }

    @Test
    @DisplayName("Регистрирует клиента и возвращает его данные")
    void registerClient_shouldReturnClient_whenRegistrationSucceeds() {
        // given
        ClientRegistrationRequest request = new ClientRegistrationRequest(
                "Иван", "Иванов", "Иванович", PHONE);

        when(userService.createClient(any(), any(), any(), any())).thenReturn(user);

        // when
        ClientResponse result = authFacadeService.registerClient(request);

        // then
        assertThat(result).isNotNull();
        assertThat(result.name()).isEqualTo(user.getName());
        verify(userService).createClient(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Отправляет SMS-код зарегистрированному клиенту")
    void sendSmsCode_shouldSendCode_whenUserExists() {
        // given
        SmsCodeRequest request = new SmsCodeRequest(PHONE);

        when(userService.getUserByPhone(any())).thenReturn(user);

        // when
        authFacadeService.sendSmsCode(request);

        // then
        verify(verificationCodeService).sendCode(any());
    }

    @Test
    @DisplayName("Выдаёт JWT и устанавливает cookie после проверки SMS-кода")
    void verifySmsAndLoginClient_shouldIssueTokenAndSetCookie_whenCodeIsValid() {
        // given
        ClientLoginRequest request = new ClientLoginRequest(PHONE, CODE);

        when(userService.getUserByPhone(any())).thenReturn(user);
        when(jwtService.generateToken(any(), any())).thenReturn(TOKEN);

        // when
        TokenResponse result = authFacadeService.verifySmsAndLoginClient(request, httpServletResponse);

        // then
        assertThat(result.token()).isEqualTo(TOKEN);
        verify(verificationCodeService).verifyCode(any(), any());
        verify(jwtCookieService).setAuthCookie(any(), any());
    }

    @Test
    @DisplayName("Возвращает данные нового сотрудника и временный пароль")
    void createEmployee_shouldReturnTemporaryPassword_whenRegistrationSucceeds() {
        // given
        EmployeeRegistrationRequest request = new EmployeeRegistrationRequest(
                "Иван", "Иванов", "Иванович", EMAIL);

        when(staffService.createEmployee(any(), any(), any(), any(), any())).thenReturn(staff);

        // when
        EmployeeResponse result = authFacadeService.createEmployee(request);

        // then
        assertThat(result).isNotNull();
        assertThat(result.email()).isEqualTo(staff.getEmail());
        assertThat(result.tempPassword()).isNotBlank();
        verify(staffService).createEmployee(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Выдаёт JWT и устанавливает cookie при входе сотрудника")
    void verifyAndLoginWithEmail_shouldIssueTokenAndSetCookie_whenCredentialsAreValid() {
        // given
        SupportLoginRequest request = new SupportLoginRequest(EMAIL, PASSWORD);

        when(staffService.validateCredentials(EMAIL, PASSWORD)).thenReturn(staff);
        when(jwtService.generateToken(any(), any())).thenReturn(TOKEN);

        // when
        TokenResponse result = authFacadeService.verifyAndLoginWithEmail(request, httpServletResponse);

        // then
        assertThat(result.token()).isEqualTo(TOKEN);
        verify(jwtCookieService).setAuthCookie(any(), any());
    }

    @Test
    @DisplayName("Устанавливает первый пароль после проверки временного")
    void setInitialPassword_shouldSetNewPassword_whenTemporaryPasswordIsValid() {
        // given
        SetInitialPasswordRequest request = new SetInitialPasswordRequest(EMAIL, PASSWORD, "newPass123");

        // when
        authFacadeService.setInitialPassword(request);

        // then
        verify(staffService).validatePassword(EMAIL, PASSWORD);
        verify(staffService).setInitialPassword(EMAIL, "newPass123");
    }

    @Test
    @DisplayName("Меняет пароль после проверки текущего")
    void changePassword_shouldSetNewPassword_whenOldPasswordIsValid() {
        // given
        ChangePasswordRequest request = new ChangePasswordRequest(PASSWORD, "newPass123");

        when(staffService.getCurrentStaff()).thenReturn(staff);

        // when
        authFacadeService.changePassword(request);

        // then
        verify(staffService).validatePassword(EMAIL, PASSWORD);
        verify(staffService).changePassword(EMAIL, "newPass123");
    }

    @Test
    @DisplayName("Отзывает JWT на оставшийся срок действия и очищает cookie")
    void logout_shouldRevokeTokenAndClearCookie_whenTokenIsValid() {
        // given
        when(jwtService.extractTokenId(TOKEN)).thenReturn(TOKEN_ID);
        when(jwtService.calculateTtl(TOKEN)).thenReturn(22L);

        // when
        authFacadeService.logout(TOKEN, httpServletResponse);

        // then
        verify(jwtBlacklistService).addToBlacklist(TOKEN_ID, 22L);
        verify(jwtCookieService).clearAuthCookie(httpServletResponse);
    }
}
