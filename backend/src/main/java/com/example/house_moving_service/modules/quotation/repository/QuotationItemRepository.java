package com.example.house_moving_service.modules.quotation.repository;

import com.example.house_moving_service.modules.quotation.entity.QuotationItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuotationItemRepository extends JpaRepository<QuotationItem, Integer> {

    /** Các dòng theo đúng thứ tự lập (id tăng dần), khớp vị trí dòng của PricingResult. */
    List<QuotationItem> findAllByQuotationIdOrderByIdAsc(Integer quotationId);

    long countByQuotationId(Integer quotationId);
}
