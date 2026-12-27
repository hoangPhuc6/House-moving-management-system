package com.example.house_moving_service.modules.identity.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.dto.request.ChangePasswordRequest;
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

        // BCrypt chỉ nhận tối đa 72 byte
        private static final int MAX_PASSWORD_BYTES = 72;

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
                // Email không phân biệt hoa thường: lưu và so theo chữ thường
                String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
                if (userRepository.existsByEmailIgnoreCase(email)) {
                        throw new AppException(ErrorCode.ERR_EMAIL_DUPLICATE);
                }

                Role customerRole = roleRepository.findByCode(RoleCode.CUSTOMER)
                                .orElseThrow(() -> new IllegalStateException(
                                                "Role CUSTOMER chưa được khởi tạo trong hệ thống!"));

                // Schema v4: họ tên, số điện thoại lưu ở users
                User user = User.builder()
                                .email(email)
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
        public static String customerCode(Long customerId) {
                return String.format("KH-%06d", customerId);
        }

        /** Tài khoản cũ có thể đã lưu email có chữ hoa: gõ đúng y thì dùng, còn lại tra theo chữ thường. */
        private String loginEmail(String input) {
                String email = input.trim();
                return userRepository.existsByEmail(email) ? email : email.toLowerCase(Locale.ROOT);
        }

        private static String blankToNull(String value) {
                return value == null || value.isBlank() ? null : value.trim();
        }

        @Transactional
        public AuthResponse login(LoginRequest request) {
                String email = loginEmail(request.getEmail());
                authenticationManager.authenticate(
                                new UsernamePasswordAuthenticationToken(email, request.getPassword()));

                User user = userRepository.findByEmail(email)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Email hoặc mật khẩu không chính xác!"));

                String token = tokenProvider.generateToken(user);

                String refreshToken = refreshTokenService.createRefreshToken(user);

                return userMapper.toAuthResponse(user, token, refreshToken);
        }

        /**
         * Đổi mật khẩu của người đang đăng nhập. Mọi thiết bị khác phải đăng nhập lại; trả phiên mới để thiết bị đang
         * dùng không bị đẩy ra.
         */
        @Transactional
        public AuthResponse changePassword(String email, ChangePasswordRequest request) {
                User user = userRepository.findByEmail(email)
                                .orElseThrow(() -> new AppException(ErrorCode.ERR_UNAUTHORIZED));
                if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
                        throw new AppException(ErrorCode.ERR_CURRENT_PASSWORD_WRONG);
                }
                if (request.getNewPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
                        throw new AppException(ErrorCode.ERR_INVALID_INPUT,
                                        "mật khẩu quá dài (tối đa 72 ký tự không dấu)");
                }
                user.setPassword(passwordEncoder.encode(request.getNewPassword()));
                userRepository.save(user);
                refreshTokenService.revokeAllOfUser(user.getId());
                return userMapper.toAuthResponse(user, tokenProvider.generateToken(user),
                                refreshTokenService.createRefreshToken(user));
        }

        // Token hết hạn bị xóa trong lúc kiểm: vẫn commit dù ném lỗi
        @Transactional(noRollbackFor = AppException.class)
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
