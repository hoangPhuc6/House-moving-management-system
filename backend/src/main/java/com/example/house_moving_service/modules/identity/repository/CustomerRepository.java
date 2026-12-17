package com.example.house_moving_service.modules.identity.repository;

import com.example.house_moving_service.modules.identity.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    // customers.id khác users.id: tìm hồ sơ khách theo tài khoản đăng nhập
    Optional<Customer> findByUserId(Long userId);

    boolean existsByCustomerCode(String customerCode);
}
