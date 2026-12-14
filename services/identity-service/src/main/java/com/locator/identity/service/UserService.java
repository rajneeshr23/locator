package com.locator.identity.service;

import com.locator.common.error.LocatorException;
import com.locator.common.web.PageResponse;
import com.locator.identity.domain.entity.UserEntity;
import com.locator.identity.domain.model.UserRole;
import com.locator.identity.dto.request.UpdateProfileRequest;
import com.locator.identity.dto.response.UserProfileResponse;
import com.locator.identity.mapper.UserMapper;
import com.locator.identity.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    public UserService(UserRepository userRepository, UserMapper userMapper) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        return userMapper.toProfileResponse(findUserOrThrow(userId));
    }

    @Transactional
    public UserProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        UserEntity user = findUserOrThrow(userId);
        if (request.name() != null && !request.name().isBlank()) {
            user.setName(request.name().trim());
        }
        if (request.preferredLanguage() != null && !request.preferredLanguage().isBlank()) {
            user.setPreferredLanguage(request.preferredLanguage().trim());
        }
        UserEntity saved = userRepository.save(user);
        return userMapper.toProfileResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<UserProfileResponse> listUsers(int page, int size) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        int boundedPage = Math.max(page, 0);
        Page<UserEntity> result = userRepository.findAll(
                PageRequest.of(boundedPage, boundedSize, Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(
                result.getContent().stream().map(userMapper::toProfileResponse).toList(),
                boundedPage,
                boundedSize,
                result.getTotalElements()
        );
    }

    @Transactional
    public UserProfileResponse updateUserRole(UUID targetUserId, UserRole role) {
        UserEntity user = findUserOrThrow(targetUserId);
        user.setRole(role);
        return userMapper.toProfileResponse(userRepository.save(user));
    }

    private UserEntity findUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> LocatorException.notFound("USER_NOT_FOUND", "User was not found"));
    }
}
