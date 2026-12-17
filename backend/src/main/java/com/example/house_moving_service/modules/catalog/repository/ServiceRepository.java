package com.example.house_moving_service.modules.catalog.repository;

import com.example.house_moving_service.modules.catalog.entity.Service;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ServiceRepository extends JpaRepository<Service, Integer> {

    @EntityGraph(attributePaths = { "serviceType" })
    List<Service> findAllByIdIn(Collection<Integer> ids);

    @EntityGraph(attributePaths = { "serviceType" })
    List<Service> findAllByIdInAndIsActive(Collection<Integer> ids, Boolean isActive);

    @EntityGraph(attributePaths = { "serviceType" })
    List<Service> findAllByIsActive(Boolean isActive);

    @EntityGraph(attributePaths = { "serviceType" })
    List<Service> findAllByServiceTypeIdAndIsActive(Integer serviceTypeId, Boolean isActive);

    @EntityGraph(attributePaths = { "serviceType" })
    List<Service> findAllByServiceTypeId(Integer serviceTypeId);

    @Override
    @EntityGraph(attributePaths = { "serviceType" })
    List<Service> findAll();

    @EntityGraph(attributePaths = { "serviceType" })
    List<Service> findAllByIsActiveTrueAndServiceType_IsActiveTrue();

    Optional<Service> findByName(String name);

    boolean existsByName(String name);

    boolean existsByNameAndServiceTypeId(String name, Integer serviceTypeId);

    boolean existsByNameAndServiceTypeIdAndIdNot(String name, Integer serviceTypeId, Integer id);

    // Dịch vụ hệ thống tự cộng theo mã cố định (cột code)
    @EntityGraph(attributePaths = {"serviceType"})
    Optional<Service> findByCode(String code);

    // Loại dịch vụ có chứa dịch vụ hệ thống không (chặn tắt loại đó)
    boolean existsByServiceTypeIdAndCodeIsNotNull(Integer serviceTypeId);
}
