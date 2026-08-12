package com.manpower.accounts.service;

import com.manpower.accounts.dto.TokenPair;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final MfaService mfaService;
    private final LoginAttemptService loginAttemptService;
    private final ScopeResolutionService scopeResolutionService;

    public AuthenticationService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            MfaService mfaService,
            LoginAttemptService loginAttemptService,
            ScopeResolutionService scopeResolutionService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.mfaService = mfaService;
        this.loginAttemptService = loginAttemptService;
        this.scopeResolutionService = scopeResolutionService;
    }

    @Transactional
    public TokenPair login(String employeeNo, String password, String mfaCode, String ipAddress) {
        if (loginAttemptService.isLocked(employeeNo, ipAddress)) {
            throw new AccountLockedException("Too many failed login attempts. Try again later.");
        }

        User user = userRepository.findByEmployeeNo(employeeNo).orElse(null);
        if (user == null || !user.isActive() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            loginAttemptService.recordFailure(employeeNo, ipAddress);
            throw new BadCredentialsException("Invalid credentials");
        }

        if (user.isMfaEnabled()) {
            if (mfaCode == null || mfaCode.isBlank()) {
                throw new MfaRequiredException();
            }
            if (!mfaService.verify(user.getMfaSecret(), mfaCode)) {
                loginAttemptService.recordFailure(employeeNo, ipAddress);
                throw new BadCredentialsException("Invalid MFA code");
            }
        }

        loginAttemptService.recordSuccess(employeeNo, ipAddress);
        user.setLastLoginAt(OffsetDateTime.now());
        return issueTokenPair(user.getId());
    }

    public TokenPair refresh(String refreshToken) {
        Claims claims;
        try {
            claims = jwtService.parse(refreshToken);
        } catch (JwtException | IllegalArgumentException e) {
            throw new BadCredentialsException("Invalid refresh token");
        }
        if (!jwtService.isRefreshToken(claims)) {
            throw new BadCredentialsException("Not a refresh token");
        }
        UUID userId = UUID.fromString(claims.getSubject());
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadCredentialsException("Unknown user"));
        if (!user.isActive()) {
            throw new BadCredentialsException("Account disabled");
        }
        return issueTokenPair(userId);
    }

    private TokenPair issueTokenPair(UUID userId) {
        List<String> roles = scopeResolutionService.roleNames(userId);
        return new TokenPair(jwtService.issueAccessToken(userId, roles), jwtService.issueRefreshToken(userId));
    }
}
