package com.axlero.dashboard.Criteria_API.authentication.security;

import com.axlero.dashboard.Criteria_API.authentication.repository.UserRepository;
import com.axlero.dashboard.Criteria_API.security.admin.PlatformAdmins;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final PlatformAdmins platformAdmins;

    /** Used by login (AuthenticationManager): the "username" is the email. */
    @Override
    public CustomUserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmail(email)
                .map(user -> new CustomUserDetails(user, platformAdmins.isPlatformAdmin(user.getId())))
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }

    /** Used by JwtAuthenticationFilter: the access token subject is the immutable user id. */
    public CustomUserDetails loadUserById(Long id) throws UsernameNotFoundException {
        return userRepository.findById(id)
                .map(user -> new CustomUserDetails(user, platformAdmins.isPlatformAdmin(user.getId())))
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }
}
