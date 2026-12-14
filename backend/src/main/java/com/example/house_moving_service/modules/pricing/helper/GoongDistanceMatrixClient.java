package com.example.house_moving_service.modules.pricing.helper;

import com.example.house_moving_service.modules.pricing.config.MapApiProperties;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Gọi Goong Distance Matrix: một lần gọi cho nhiều điểm đi và nhiều điểm đến.
 * Chỉ lo phần gọi HTTP và đọc JSON; không có quy tắc nghiệp vụ, không tự tính dự phòng.
 */
@Component
@Slf4j
public class GoongDistanceMatrixClient {

    private static final String BASE_URL = "https://rsapi.goong.io/DistanceMatrix";
    // Ngăn cách nhiều điểm trong origins / destinations ("|" đã mã hóa cho URL)
    private static final String POINT_SEPARATOR = "%7C";

    private final MapApiProperties mapApiProperties;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient;

    @Autowired
    public GoongDistanceMatrixClient(MapApiProperties mapApiProperties) {
        this(mapApiProperties, HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(mapApiProperties.getConnectTimeoutMs() > 0
                        ? mapApiProperties.getConnectTimeoutMs() : 2000))
                .build());
    }

    // Cho test truyền HttpClient giả lập, không gọi mạng thật
    GoongDistanceMatrixClient(MapApiProperties mapApiProperties, HttpClient httpClient) {
        this.mapApiProperties = mapApiProperties;
        this.httpClient = httpClient;
    }

    /**
     * Km đường bộ từ mỗi điểm đi tới mỗi điểm đến.
     *
     * @return km[i][j] từ origins[i] tới destinations[j] (2 chữ số thập phân); ô null nếu Goong không tìm được đường;
     *         cả mảng null nếu không gọi được (tắt cấu hình, thiếu API key, không phải Goong, lỗi mạng, lỗi HTTP)
     */
    public BigDecimal[][] distances(List<GeoPoint> origins, List<GeoPoint> destinations) {
        if (!isEnabled()) {
            return null;
        }
        String uri = BASE_URL + "?origins=" + join(origins) + "&destinations=" + join(destinations)
                + "&vehicle=car&api_key=" + mapApiProperties.getApiKey().trim();
        try {
            int readTimeout = mapApiProperties.getReadTimeoutMs() > 0 ? mapApiProperties.getReadTimeoutMs() : 3000;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uri))
                    .timeout(Duration.ofMillis(readTimeout))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Goong API returned HTTP status {}: {}", response.statusCode(), response.body());
                return null;
            }
            return parse(response.body(), origins.size(), destinations.size());
        } catch (Exception e) {
            log.warn("Failed to call Goong Distance Matrix API: {}", e.getMessage());
            return null;
        }
    }

    private boolean isEnabled() {
        if (!mapApiProperties.isEnabled() || mapApiProperties.getApiKey() == null
                || mapApiProperties.getApiKey().isBlank()) {
            return false;
        }
        if (!"GOONG".equalsIgnoreCase(mapApiProperties.getProvider())) {
            log.debug("Unsupported map provider: {}", mapApiProperties.getProvider());
            return false;
        }
        return true;
    }

    private BigDecimal[][] parse(String body, int originCount, int destinationCount) throws Exception {
        JsonNode rows = objectMapper.readTree(body).path("rows");
        BigDecimal[][] km = new BigDecimal[originCount][destinationCount];
        for (int i = 0; i < originCount; i++) {
            for (int j = 0; j < destinationCount; j++) {
                JsonNode element = rows.path(i).path("elements").path(j);
                String status = element.path("status").asText();
                if ("OK".equalsIgnoreCase(status)) {
                    long meters = element.path("distance").path("value").asLong();
                    km[i][j] = BigDecimal.valueOf(meters).divide(BigDecimal.valueOf(1000), 2, RoundingMode.HALF_UP);
                } else {
                    log.warn("Goong API returned non-OK element status at [{}][{}]: {}", i, j, status);
                }
            }
        }
        return km;
    }

    private static String join(List<GeoPoint> points) {
        return points.stream()
                .map(p -> String.format(Locale.US, "%f,%f", p.lat().doubleValue(), p.lng().doubleValue()))
                .collect(Collectors.joining(POINT_SEPARATOR));
    }
}
