package com.example.house_moving_service.modules.identity.seeder;

import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class RoleSeeder implements CommandLineRunner {

    private final RoleRepository roleRepository;

    @Override
    public void run(String... args) {
        seedRoles();
    }

    private void seedRoles() {
        // Trùng với V2__seed.sql; chỉ thêm khi DB thiếu (vd DB tạo không qua Flyway)
        List<Role> defaultRoles = List.of(
                Role.builder()
                        .code(RoleCode.ADMIN)
                        .name("Quản trị viên")
                        .description("Quản lý bảng giá, tài khoản, xác nhận thanh toán, duyệt hoàn cọc và khiếu nại")
                        .isActive(true)
                        .build(),
                Role.builder()
                        .code(RoleCode.COORDINATOR)
                        .name("Điều phối viên")
                        .description("Phân khảo sát, lập báo giá gói chỉ thuê xe, gán xe và đội")
                        .isActive(true)
                        .build(),
                Role.builder()
                        .code(RoleCode.STAFF)
                        .name("Nhân viên")
                        .description("Khảo sát, lập báo giá, vận chuyển; trưởng nhóm lập báo giá phát sinh")
                        .isActive(true)
                        .build(),
                Role.builder()
                        .code(RoleCode.CUSTOMER)
                        .name("Khách hàng")
                        .description("Đặt đơn, gửi ảnh khảo sát, chấp nhận báo giá, thanh toán")
                        .isActive(true)
                        .build());

        for (Role role : defaultRoles) {
            if (!roleRepository.existsByCode(role.getCode())) {
                roleRepository.save(role);
                log.info("Seeded role thành công: {} - {}", role.getCode(), role.getName());
            }
        }
    }
}
