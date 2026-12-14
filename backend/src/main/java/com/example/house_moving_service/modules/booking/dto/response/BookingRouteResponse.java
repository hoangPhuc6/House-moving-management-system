package com.example.house_moving_service.modules.booking.dto.response;

import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BookingRouteResponse {

    private Integer id;
    private String pickupProvince;
    private String pickupWard;
    private String pickupStreet;
    private String pickupAddress;
    private BigDecimal pickupLat;
    private BigDecimal pickupLng;
    private HouseType pickupHouseType;
    private Integer pickupFloor;
    private String pickupNote;
    private String dropoffProvince;
    private String dropoffWard;
    private String dropoffStreet;
    private String dropoffAddress;
    private BigDecimal dropoffLat;
    private BigDecimal dropoffLng;
    private HouseType dropoffHouseType;
    private Integer dropoffFloor;
    private String dropoffNote;
    private BigDecimal estimatedDistanceKm;
    private BigDecimal depotToPickupKm;
    private BigDecimal depotToDropoffKm;
    private Boolean outOfServiceArea;
}

