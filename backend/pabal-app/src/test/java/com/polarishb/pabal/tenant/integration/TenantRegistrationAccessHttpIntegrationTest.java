package com.polarishb.pabal.tenant.integration;

import com.polarishb.pabal.PabalApplication;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 실제 security filter chain 과 GlobalExceptionHandler 를 거쳐, tenant 등록 관리 endpoint 가
 * registrationId 만으로는 열리지 않고 관리 토큰(X-Registration-Token)을 요구하는지 검증한다.
 */
@PabalSpringBootIntegrationTest(
        classes = PabalApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TenantRegistrationAccessHttpIntegrationTest {

    private static final String TOKEN_HEADER = "X-Registration-Token";
    private static final String ACCESS_DENIED_CODE = "TNT403001";

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Test
    void registration_management_endpoints_require_the_management_token_issued_at_creation() throws Exception {
        HttpResponse<String> created = send(
                request("/api/v1/tenant-registrations")
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("""
                                {"tenantName": "Acme", "domainName": "access-%s.example.com"}
                                """.formatted(UUID.randomUUID())))
        );
        assertThat(created.statusCode()).isEqualTo(201);
        String registrationId = jsonString(created.body(), "registrationId");
        String managementToken = jsonString(created.body(), "managementToken");
        String detailPath = "/api/v1/tenant-registrations/" + registrationId;

        HttpResponse<String> withoutToken = send(request(detailPath).GET());
        HttpResponse<String> withWrongToken = send(request(detailPath).header(TOKEN_HEADER, "wrong-token").GET());
        HttpResponse<String> withToken = send(request(detailPath).header(TOKEN_HEADER, managementToken).GET());
        HttpResponse<String> unknownRegistration = send(
                request("/api/v1/tenant-registrations/" + UUID.randomUUID())
                        .header(TOKEN_HEADER, managementToken)
                        .GET()
        );

        assertDenied(withoutToken);
        assertDenied(withWrongToken);
        assertDenied(unknownRegistration);
        assertThat(withToken.statusCode()).isEqualTo(200);
        assertThat(withToken.body())
                .contains(registrationId)
                .doesNotContain("managementToken")
                .doesNotContain(managementToken);

        for (String action : new String[]{"verification-token", "activation", "reverification"}) {
            assertDenied(send(request(detailPath + "/" + action).POST(HttpRequest.BodyPublishers.noBody())));
        }

        HttpResponse<String> renewed = send(
                request(detailPath + "/verification-token")
                        .header(TOKEN_HEADER, managementToken)
                        .POST(HttpRequest.BodyPublishers.noBody())
        );
        assertThat(renewed.statusCode()).isEqualTo(200);
        assertThat(renewed.body()).doesNotContain(managementToken);
    }

    private void assertDenied(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains(ACCESS_DENIED_CODE);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String jsonString(String body, String field) {
        Matcher matcher = Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
        assertThat(matcher.find()).as("field %s in %s", field, body).isTrue();
        return matcher.group(1);
    }
}
