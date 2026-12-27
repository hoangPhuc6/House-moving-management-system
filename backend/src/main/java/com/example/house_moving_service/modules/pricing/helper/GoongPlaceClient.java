package com.example.house_moving_service.modules.pricing.helper;

import com.example.house_moving_service.modules.pricing.config.MapApiProperties;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Gọi Goong Place API bản v2 (trả tên phường / xã theo đơn vị hành chính mới): gợi ý địa chỉ và tọa độ của một địa chỉ.
 * Chỉ lo phần gọi HTTP và đọc JSON. Không gọi được thì trả rỗng, không ném lỗi.
 */
@Component
@Slf4j
public class GoongPlaceClient {

    private static final String BASE_URL = "https://rsapi.goong.io/v2/place";

    private final MapApiProperties mapApiProperties;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient;

    @Autowired
    public GoongPlaceClient(MapApiProperties mapApiProperties) {
        this(mapApiProperties, HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(mapApiProperties.getConnectTimeoutMs() > 0
                        ? mapApiProperties.getConnectTimeoutMs() : 2000))
                .build());
    }

    // Cho test truyền HttpClient giả lập, không gọi mạng thật
    GoongPlaceClient(MapApiProperties mapApiProperties, HttpClient httpClient) {
        this.mapApiProperties = mapApiProperties;
        this.httpClient = httpClient;
    }

    /** Một địa chỉ Goong gợi ý; description gồm cả phường và tỉnh ở cuối. */
    public record Place(String placeId, String description, String commune, String province) {
    }

    /** Các địa chỉ khớp với chữ đang gõ, ưu tiên gần điểm near. */
    public List<Place> autocomplete(String input, GeoPoint near, int limit) {
        JsonNode root = get("/autocomplete?input=" + encode(input)
                + String.format(Locale.US, "&location=%f,%f", near.lat().doubleValue(), near.lng().doubleValue())
                + "&limit=" + limit);
        List<Place> places = new ArrayList<>();
        if (root != null) {
            for (JsonNode p : root.path("predictions")) {
                JsonNode area = p.path("compound");
                places.add(new Place(p.path("place_id").asText(""), p.path("description").asText(""),
                        area.path("commune").asText(""), area.path("province").asText("")));
            }
        }
        return places;
    }

    /** Tọa độ của một địa chỉ đã gợi ý. */
    public Optional<GeoPoint> locate(String placeId) {
        JsonNode root = get("/detail?place_id=" + encode(placeId));
        if (root == null) {
            return Optional.empty();
        }
        JsonNode location = root.path("result").path("geometry").path("location");
        if (!location.path("lat").isNumber() || !location.path("lng").isNumber()) {
            return Optional.empty();
        }
        return Optional.of(new GeoPoint(location.path("lat").decimalValue(), location.path("lng").decimalValue()));
    }

    private JsonNode get(String pathAndQuery) {
        if (!isEnabled()) {
            return null;
        }
        try {
            int readTimeout = mapApiProperties.getReadTimeoutMs() > 0 ? mapApiProperties.getReadTimeoutMs() : 3000;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + pathAndQuery + "&api_key=" + encode(mapApiProperties.getApiKey().trim())))
                    .timeout(Duration.ofMillis(readTimeout))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Goong Place API returned HTTP status {}", response.statusCode());
                return null;
            }
            return objectMapper.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("Failed to call Goong Place API: {}", e.getMessage());
            return null;
        }
    }

    private boolean isEnabled() {
        return mapApiProperties.isEnabled()
                && "GOONG".equalsIgnoreCase(mapApiProperties.getProvider())
                && mapApiProperties.getApiKey() != null
                && !mapApiProperties.getApiKey().isBlank();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
