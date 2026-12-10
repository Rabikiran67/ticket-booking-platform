package com.ticketbooking.user.user;

import com.ticketbooking.user.common.UserNotFoundException;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProfileService {

    private final UserRepository userRepository;

    public UserProfileService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserResponse getById(UUID id) {
        return userRepository.findById(id).map(UserResponse::from).orElseThrow(UserNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public UserPageResponse list(Pageable pageable) {
        Page<User> page = userRepository.findAll(pageable);
        return new UserPageResponse(
                page.getContent().stream().map(UserResponse::from).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
