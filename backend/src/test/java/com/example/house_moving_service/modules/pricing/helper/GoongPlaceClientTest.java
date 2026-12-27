package com.example.house_moving_service.modules.pricing.helper;

import com.example.house_moving_service.modules.pricing.config.MapApiProperties;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.helper.GoongPlaceClient.Place;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Giả lập HTTP, không gọi mạng thật. */
class GoongPlaceClientTest {

    private static final GeoPoint DEPOT = new GeoPoint(new BigDecimal("10.8016"), new BigDecimal("106.6527"));

    private MapApiProperties properties;
    private HttpClient httpClient;
    private GoongPlaceClient client;

    @BeforeEach
    void setUp() {
        properties = new MapApiProperties();
        properties.setEnabled(true);
        properties.setApiKey("TEST_API_KEY");
        httpClient = mock(HttpClient.class);
        client = new GoongPlaceClient(properties, httpClient);
    }

    @SuppressWarnings("unchecked")
    private void stub(int statusCode, String body) throws IOException, InterruptedException {
        HttpResponse<String> response = mock(HttpResponse.class);
        doReturn(statusCode).when(response).statusCode();
        doReturn(body).when(response).body();
        doReturn(response).when(httpClient).send(any(HttpRequest.class), any());
    }

    @Test
    @DisplayName("Gợi ý: đọc đủ mã, địa chỉ, phường, tỉnh; chữ gõ được mã hóa trong URL")
    void autocomplete() throws Exception {
        stub(200, """
                {"predictions":[{"description":"35A Nguyễn Thị Út, Đông Hòa, Hồ Chí Minh","place_id":"p1",
                "compound":{"commune":"Đông Hòa","province":"Hồ Chí Minh"}}]}""");

        assertThat(client.autocomplete("35A & Út", DEPOT, 10)).containsExactly(
                new Place("p1", "35A Nguyễn Thị Út, Đông Hòa, Hồ Chí Minh", "Đông Hòa", "Hồ Chí Minh"));
        verify(httpClient).send(argThat(req -> {
            String uri = req.uri().toString();
            return uri.startsWith("https://rsapi.goong.io/v2/place/autocomplete?input=35A+%26+%C3%9At&")
                    && uri.contains("location=10.801600,106.652700") && uri.contains("api_key=TEST_API_KEY");
        }), any());
    }

    @Test
    @DisplayName("Tọa độ: đọc lat, lng; mã không tồn tại thì rỗng")
    void locate() throws Exception {
        stub(200, "{\"result\":{\"geometry\":{\"location\":{\"lat\":10.89233,\"lng\":106.7871449}}},\"status\":\"OK\"}");
        assertThat(client.locate("p1")).contains(new GeoPoint(new BigDecimal("10.89233"), new BigDecimal("106.7871449")));

        stub(200, "{\"result\":null,\"status\":\"NOT_FOUND\"}");
        assertThat(client.locate("sai")).isEmpty();
    }

    @Test
    @DisplayName("Lỗi HTTP hoặc lỗi mạng: trả rỗng, không ném lỗi")
    void failures() throws Exception {
        stub(403, "{}");
        assertThat(client.autocomplete("35A", DEPOT, 10)).isEmpty();
        assertThat(client.locate("p1")).isEmpty();

        doThrow(new IOException("timed out")).when(httpClient).send(any(HttpRequest.class), any());
        assertThat(client.autocomplete("35A", DEPOT, 10)).isEmpty();
        assertThat(client.locate("p1")).isEmpty();
    }

    @Test
    @DisplayName("Không có API key: trả rỗng, không gọi HTTP")
    void noKey() {
        properties.setApiKey(" ");
        assertThat(client.autocomplete("35A", DEPOT, 10)).isEmpty();
        assertThat(client.locate("p1")).isEmpty();
        verifyNoInteractions(httpClient);
    }
}
