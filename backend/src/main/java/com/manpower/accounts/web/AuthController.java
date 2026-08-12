package com.manpower.accounts.web;

import com.manpower.accounts.dto.LoginRequest;
import com.manpower.accounts.dto.MeResponse;
import com.manpower.accounts.dto.MfaConfirmRequest;
import com.manpower.accounts.dto.MfaDisableRequest;
import com.manpower.accounts.dto.MfaSetupResponse;
import com.manpower.accounts.dto.PrivacyNoticeAckRequest;
import com.manpower.accounts.dto.RefreshRequest;
import com.manpower.accounts.dto.TokenPair;
import com.manpower.accounts.entity.PrivacyNotice;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.service.AccountLockedException;
import com.manpower.accounts.service.AuthenticationService;
import com.manpower.accounts.service.MfaRequiredException;
import com.manpower.accounts.service.MfaService;
import com.manpower.accounts.service.ScopeResolutionService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final UserRepository userRepository;
    private final ScopeResolutionService scopeResolutionService;
    private final CurrentUserService currentUserService;
    private final MfaService mfaService;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;

    public AuthController(
            AuthenticationService authenticationService,
            UserRepository userRepository,
            ScopeResolutionService scopeResolutionService,
            CurrentUserService currentUserService,
            MfaService mfaService,
            PasswordEncoder passwordEncoder,
            EmployeeRepository employeeRepository,
            EmployeeService employeeService) {
        this.authenticationService = authenticationService;
        this.userRepository = userRepository;
        this.scopeResolutionService = scopeResolutionService;
        this.currentUserService = currentUserService;
        this.mfaService = mfaService;
        this.passwordEncoder = passwordEncoder;
        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
    }

    @PostMapping("/token")
    public TokenPair token(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return authenticationService.login(
                request.employeeNo(), request.password(), request.mfaCode(), clientIp(httpRequest));
    }

    @PostMapping("/token/refresh")
    public TokenPair refresh(@Valid @RequestBody RefreshRequest request) {
        return authenticationService.refresh(request.refreshToken());
    }

    @GetMapping("/me")
    @Transactional(readOnly = true)
    public MeResponse me() {
        User user = currentUser();
        var employee = employeeRepository.findByUserId(user.getId())
                .map(employeeService::toResponse)
                .orElse(null);
        return new MeResponse(
                user.getId(),
                user.getEmployeeNo(),
                scopeResolutionService.roleNames(user.getId()),
                user.isMfaEnabled(),
                user.getPrivacyNoticeAckVersion(),
                PrivacyNotice.CURRENT_VERSION,
                employee);
    }

    @PostMapping("/privacy-notice/ack")
    @Transactional
    public MeResponse acknowledgePrivacyNotice(@Valid @RequestBody PrivacyNoticeAckRequest request) {
        User user = currentUser();
        user.setPrivacyNoticeAckVersion(request.version());
        user.setPrivacyNoticeAckAt(OffsetDateTime.now());
        return me();
    }

    @PostMapping("/mfa/setup")
    public MfaSetupResponse setupMfa() {
        User user = currentUser();
        String secret = mfaService.generateSecret();
        return new MfaSetupResponse(secret, mfaService.qrCodeDataUri(user.getEmployeeNo(), secret));
    }

    @PostMapping("/mfa/confirm")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmMfa(@Valid @RequestBody MfaConfirmRequest request) {
        if (!mfaService.verify(request.secret(), request.code())) {
            throw new org.springframework.security.authentication.BadCredentialsException("Invalid MFA code");
        }
        User user = currentUser();
        user.setMfaSecret(request.secret());
        user.setMfaEnabled(true);
    }

    @PostMapping("/mfa/disable")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disableMfa(@Valid @RequestBody MfaDisableRequest request) {
        User user = currentUser();
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new org.springframework.security.authentication.BadCredentialsException("Invalid password");
        }
        user.setMfaEnabled(false);
        user.setMfaSecret("");
    }

    private User currentUser() {
        return userRepository.findById(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private String clientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    @ExceptionHandler(MfaRequiredException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleMfaRequired() {
        return org.springframework.http.ResponseEntity.badRequest().body(Map.of("mfaRequired", true));
    }

    @ExceptionHandler(AccountLockedException.class)
    public ProblemDetail handleLocked(AccountLockedException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.LOCKED, ex.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Invalid credentials");
    }
}
