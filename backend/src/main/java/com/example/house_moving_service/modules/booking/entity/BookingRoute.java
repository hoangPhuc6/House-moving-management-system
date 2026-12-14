package com.example.house_moving_service.modules.booking.entity;

import com.example.house_moving_service.modules.booking.enums.HouseType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Lộ trình của đơn (1-1 với bookings): điểm đi, điểm đến theo địa chỉ 2 cấp (tỉnh/thành → phường/xã) và khoảng cách. */
@Entity
@Table(name = "booking_routes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingRoute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false, unique = true)
    private Booking booking;

    // ---------- Điểm đi ----------

    @Column(name = "pickup_province", nullable = false, length = 100)
    private String pickupProvince;

    @Column(name = "pickup_ward", nullable = false, length = 100)
    private String pickupWard;

    @Column(name = "pickup_street", nullable = false, length = 255)
    private String pickupStreet;

    // Địa chỉ đầy đủ để hiển thị
    @Column(name = "pickup_address", nullable = false, length = 500)
    private String pickupAddress;

    @Column(name = "pickup_lat", precision = 10, scale = 7)
    private BigDecimal pickupLat;

    @Column(name = "pickup_lng", precision = 10, scale = 7)
    private BigDecimal pickupLng;

    @Enumerated(EnumType.STRING)
    @Column(name = "pickup_house_type", nullable = false, length = 50)
    private HouseType pickupHouseType;

    // Tầng khách khai
    @Column(name = "pickup_floor", nullable = false)
    private int pickupFloor;

    @Column(name = "pickup_note", columnDefinition = "text")
    private String pickupNote;

    // ---------- Điểm đến ----------

    @Column(name = "dropoff_province", nullable = false, length = 100)
    private String dropoffProvince;

    @Column(name = "dropoff_ward", nullable = false, length = 100)
    private String dropoffWard;

    @Column(name = "dropoff_street", nullable = false, length = 255)
    private String dropoffStreet;

    @Column(name = "dropoff_address", nullable = false, length = 500)
    private String dropoffAddress;

    @Column(name = "dropoff_lat", precision = 10, scale = 7)
    private BigDecimal dropoffLat;

    @Column(name = "dropoff_lng", precision = 10, scale = 7)
    private BigDecimal dropoffLng;

    @Enumerated(EnumType.STRING)
    @Column(name = "dropoff_house_type", nullable = false, length = 50)
    private HouseType dropoffHouseType;

    @Column(name = "dropoff_floor", nullable = false)
    private int dropoffFloor;

    @Column(name = "dropoff_note", columnDefinition = "text")
    private String dropoffNote;

    // ---------- Khoảng cách ----------

    // Điểm đi → điểm đến, API bản đồ gợi ý
    @Column(name = "estimated_distance_km", precision = 10, scale = 2)
    private BigDecimal estimatedDistanceKm;

    @Column(name = "depot_to_pickup_km", precision = 10, scale = 2)
    private BigDecimal depotToPickupKm;

    @Column(name = "depot_to_dropoff_km", precision = 10, scale = 2)
    private BigDecimal depotToDropoffKm;

    // Snapshot lúc đặt: có điểm ngoài bán kính phục vụ, đã báo khách có phí ngoài vùng
    @Column(name = "out_of_service_area", nullable = false)
    private boolean outOfServiceArea;
}

