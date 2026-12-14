package com.locator.identity.mapper;

import com.locator.identity.domain.entity.UserEntity;
import com.locator.identity.dto.response.UserProfileResponse;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserProfileResponse toProfileResponse(UserEntity user) {
        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                user.getPreferredLanguage(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
