package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.engine.SampleOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.service.impl.QuotePreviewServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QuotePreviewServiceImplTest {

    @Test
    @DisplayName("Nạp bảng giá rồi tính bằng engine: đơn mẫu v1 → 2.188.000, cọc 437.600")
    void preview() {
        PriceBookLoader loader = mock(PriceBookLoader.class);
        when(loader.load()).thenReturn(SampleOrder.priceBook());

        PricingResult r = new QuotePreviewServiceImpl(loader).preview(SampleOrder.v1Input());

        verify(loader).load();
        assertEquals(7, r.lines().size());
        assertEquals(0, new BigDecimal("2188000").compareTo(r.finalAmount()));
        assertEquals(0, new BigDecimal("437600").compareTo(r.depositRequired()));
    }
}
