package com.example.house_moving_service.modules.identity.service;

import com.example.house_moving_service.modules.identity.dto.request.UpdateProfileRequest;
import com.example.house_moving_service.modules.identity.dto.response.UserResponse;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.mapper.UserMapper;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(String email) {
        return userMapper.toUserResponse(findByEmail(email));
    }

    /**
     * Sửa hồ sơ của chính mình. Họ tên, số điện thoại ghi vào users (schema v4); ngày sinh chỉ khách có (customers).
     * Hồ sơ staff do Admin quản lý nên không sửa ở đây.
     */
    @Transactional
    public UserResponse updateCurrentUser(String email, UpdateProfileRequest request) {
        User user = findByEmail(email);
        user.setFullName(request.getFullName().trim());
        String phone = request.getPhoneNumber();
        user.setPhoneNumber(phone == null || phone.isBlank() ? null : phone.trim());
        if (user.getCustomer() != null) {
            user.getCustomer().setBirthday(request.getBirthday());
        }
        return userMapper.toUserResponse(user);
    }

    private User findByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy người dùng!"));
    }
}
