package com.axlero.dashboard.Criteria_API.authentication.service;

import com.axlero.dashboard.Criteria_API.authentication.dto.RegisterRequest;
import com.axlero.dashboard.Criteria_API.authentication.dto.UserResponse;
import com.axlero.dashboard.Criteria_API.authentication.entity.User;
import com.axlero.dashboard.Criteria_API.authentication.enums.UserStatus;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.authentication.repository.UserRepository;
import com.axlero.dashboard.Criteria_API.authentication.validation.PasswordPolicy;
import com.axlero.dashboard.Criteria_API.demo.DemoAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RegisterService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<DemoAccountService> demoAccountService;

    /**
     * Field-level rules (email format/length, displayName length, password policy) are Bean Validation
     * annotations on RegisterRequest, checked by @Valid in the controller (-> 400 with fieldErrors).
     * The password policy is checked again here with the same PasswordPolicy, so no caller can skip it.
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        PasswordPolicy.check(request.password()).ifPresent(message -> {
            throw ApiException.invalidField("password", message);
        });
        if (userRepository.existsByEmail(request.email())) {
            throw ApiException.conflict("Email is already registered");
        }

        User user = new User();
        user.setEmail(request.email());
        user.setDisplayName(request.displayName());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setStatus(UserStatus.ACTIVE);

        try {
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) { // two requests racing past the exists check
            throw ApiException.conflict("Email is already registered");
        }
        final User savedUser = user;
        demoAccountService.ifAvailable(svc -> svc.attachToDemoWorkspaceIfPresent(savedUser));
        return UserResponse.from(user);
    }
}

