package com.example.house_moving_service.modules.identity.service;

import com.example.house_moving_service.modules.identity.dto.request.LoginRequest;
import com.example.house_moving_service.modules.identity.dto.request.RegisterRequest;
import com.example.house_moving_service.modules.identity.dto.response.AuthResponse;
import com.example.house_moving_service.modules.identity.dto.response.TokenRefreshResponse;
import com.example.house_moving_service.modules.identity.dto.response.UserResponse;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.RefreshToken;
import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.mapper.UserMapper;
import com.example.house_moving_service.modules.identity.repository.CustomerRepository;
import com.example.house_moving_service.modules.identity.repository.RoleRepository;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import com.example.house_moving_service.security.jwt.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

        private final UserRepository userRepository;
        private final CustomerRepository customerRepository;
        private final PasswordEncoder passwordEncoder;
        private final AuthenticationManager authenticationManager;
        private final JwtTokenProvider tokenProvider;
        private final RoleRepository roleRepository;
        private final UserMapper userMapper;
        private final RefreshTokenService refreshTokenService;

        @Transactional
        public UserResponse register(RegisterRequest request) {
                if (userRepository.existsByEmail(request.getEmail())) {
                        throw new IllegalArgumentException("Email đã được sử dụng!");
                }

                Role customerRole = roleRepository.findByCode(RoleCode.CUSTOMER)
                                .orElseThrow(() -> new IllegalStateException(
                                                "Role CUSTOMER chưa được khởi tạo trong hệ thống!"));

                // Schema v4: họ tên, số điện thoại lưu ở users
                User user = User.builder()
                                .email(request.getEmail())
                                .password(passwordEncoder.encode(request.getPassword()))
                                .fullName(request.getFullName().trim())
                                .phoneNumber(blankToNull(request.getPhoneNumber()))
                                .isActive(true)
                                .build();
                user.addRole(customerRole);
                user = userRepository.save(user);

                // customers có id riêng, user_id là khóa ngoại; mã khách sinh từ customers.id sau khi insert
                Customer customer = customerRepository.saveAndFlush(Customer.builder()
                                .userId(user.getId())
                                .birthday(request.getBirthday())
                                .build());
                customer.setCustomerCode(customerCode(customer.getId()));
                // Ghi mã khách ngay, không đợi tới lúc commit (truy vấn SQL trong cùng transaction mới thấy)
                customer = customerRepository.saveAndFlush(customer);
                user.setCustomer(customer);

                return userMapper.toUserResponse(user);
        }

        // KH-000123: cùng dạng với dữ liệu mẫu trong V2__seed.sql
        static String customerCode(Long customerId) {
                return String.format("KH-%06d", customerId);
        }

        private static String blankToNull(String value) {
                return value == null || value.isBlank() ? null : value.trim();
        }

        @Transactional
        public AuthResponse login(LoginRequest request) {
                authenticationManager.authenticate(
                                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));

                User user = userRepository.findByEmail(request.getEmail())
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Email hoặc mật khẩu không chính xác!"));

                String token = tokenProvider.generateToken(user);

                String refreshToken = refreshTokenService.createRefreshToken(user);

                return userMapper.toAuthResponse(user, token, refreshToken);
        }

        @Transactional
        public TokenRefreshResponse refreshToken(String refreshToken) {
            RefreshToken validToken = refreshTokenService.verifyRefreshToken(refreshToken);
            User user = validToken.getUser();
            String accessToken = tokenProvider.generateToken(user);
            return TokenRefreshResponse.builder()
                    .accessToken(accessToken)
                    .refreshToken(refreshToken)
                    .build();
        }
}
