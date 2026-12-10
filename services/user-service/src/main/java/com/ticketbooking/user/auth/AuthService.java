package com.ticketbooking.user.auth;

import com.ticketbooking.user.common.EmailAlreadyRegisteredException;
import com.ticketbooking.user.common.InvalidCredentialsException;
import com.ticketbooking.user.security.JwtTokenService;
import com.ticketbooking.user.user.Roles;
import com.ticketbooking.user.user.User;
import com.ticketbooking.user.user.UserRepository;
import com.ticketbooking.user.user.UserResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private String dummyPasswordHash;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-not-a-user");
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new EmailAlreadyRegisteredException();
        }
        User user = new User(request.email(), passwordEncoder.encode(request.password()), request.fullName());
        user.setRole(Roles.USER);
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email()).orElse(null);
        String hash = user == null ? dummyPasswordHash : user.getPasswordHash();
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (user == null || !passwordMatches) {
            throw new InvalidCredentialsException();
        }
        String accessToken = jwtTokenService.createAccessToken(user.getId(), user.getEmail(), user.getRole());
        return new TokenResponse(accessToken, "Bearer", jwtTokenService.expiresInSeconds());
    }
}
