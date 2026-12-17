package com.example.house_moving_service.modules.pricing.helper;

import com.example.house_moving_service.modules.pricing.config.MapApiProperties;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Giả lập HTTP, không gọi mạng thật. */
class GoongDistanceMatrixClientTest {

    private static final GeoPoint DEPOT = new GeoPoint(new BigDecimal("10.8016"), new BigDecimal("106.6527"));
    private static final GeoPoint PICKUP = new GeoPoint(new BigDecimal("10.7725"), new BigDecimal("106.6980"));
    private static final GeoPoint DROPOFF = new GeoPoint(new BigDecimal("10.8185"), new BigDecimal("106.6588"));

    private MapApiProperties mapApiProperties;
    private HttpClient httpClient;
    private GoongDistanceMatrixClient client;

    @BeforeEach
    void setUp() {
        mapApiProperties = new MapApiProperties();
        mapApiProperties.setEnabled(true);
        mapApiProperties.setProvider("GOONG");
        mapApiProperties.setApiKey("TEST_API_KEY");
        httpClient = mock(HttpClient.class);
        client = new GoongDistanceMatrixClient(mapApiProperties, httpClient);
    }

    @SuppressWarnings("unchecked")
    private void stub(int statusCode, String body) throws IOException, InterruptedException {
        HttpResponse<String> response = mock(HttpResponse.class);
        doReturn(statusCode).when(response).statusCode();
        doReturn(body).when(response).body();
        doReturn(response).when(httpClient).send(any(HttpRequest.class), any());
    }

    @Test
    @DisplayName("Ma trận 2 × 2: đổi mét sang km, đúng vị trí hàng / cột; URL có đủ điểm ngăn bằng %7C và API key")
    void matrix() throws Exception {
        stub(200, "{\"rows\":["
                + "{\"elements\":[{\"status\":\"OK\",\"distance\":{\"value\":6000}},{\"status\":\"OK\",\"distance\":{\"value\":24000}}]},"
                + "{\"elements\":[{\"status\":\"OK\",\"distance\":{\"value\":0}},{\"status\":\"OK\",\"distance\":{\"value\":14320}}]}]}");

        BigDecimal[][] km = client.distances(List.of(DEPOT, PICKUP), List.of(PICKUP, DROPOFF));

        assertThat(km[0][0]).isEqualByComparingTo("6");
        assertThat(km[0][1]).isEqualByComparingTo("24");
        assertThat(km[1][1]).isEqualByComparingTo("14.32");
        verify(httpClient).send(argThat(req -> {
            String uri = req.uri().toString();
            return uri.contains("origins=10.801600,106.652700%7C10.772500,106.698000")
                    && uri.contains("destinations=10.772500,106.698000%7C10.818500,106.658800")
                    && uri.contains("api_key=TEST_API_KEY");
        }), any());
    }

    @Test
    @DisplayName("Ô Goong không tìm được đường (status khác OK) → ô đó null, các ô khác vẫn có số")
    void nonOkElement() throws Exception {
        stub(200, "{\"rows\":[{\"elements\":[{\"status\":\"OK\",\"distance\":{\"value\":7320}},{\"status\":\"ZERO_RESULTS\"}]}]}");

        BigDecimal[][] km = client.distances(List.of(PICKUP), List.of(DROPOFF, DEPOT));

        assertThat(km[0][0]).isEqualByComparingTo("7.32");
        assertThat(km[0][1]).isNull();
    }

    @Test
    @DisplayName("Lỗi HTTP (API key sai) → null")
    void httpError() throws Exception {
        stub(403, "{\"error\":\"invalid api key\"}");
        assertThat(client.distances(List.of(PICKUP), List.of(DROPOFF))).isNull();
    }

    @Test
    @DisplayName("Lỗi mạng → null, không ném lỗi ra ngoài")
    void networkError() throws Exception {
        doThrow(new IOException("connect timed out")).when(httpClient).send(any(HttpRequest.class), any());
        assertThat(client.distances(List.of(PICKUP), List.of(DROPOFF))).isNull();
    }

    @Test
    @DisplayName("Tắt cấu hình, thiếu API key hoặc không phải Goong → null, không gọi HTTP")
    void disabled() {
        mapApiProperties.setEnabled(false);
        assertThat(client.distances(List.of(PICKUP), List.of(DROPOFF))).isNull();

        mapApiProperties.setEnabled(true);
        mapApiProperties.setApiKey(" ");
        assertThat(client.distances(List.of(PICKUP), List.of(DROPOFF))).isNull();

        mapApiProperties.setApiKey("TEST_API_KEY");
        mapApiProperties.setProvider("OTHER");
        assertThat(client.distances(List.of(PICKUP), List.of(DROPOFF))).isNull();
        verifyNoInteractions(httpClient);
    }
}
