package com.evconnect;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Signs in, searches by voice, books and pays against a throw-away in-memory database. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureMockMvc
class BookingFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private JsonNode call(String url, String token, String body) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) request.header("Authorization", "Bearer " + token);
        String text = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(text);
    }

    @Test
    void searchBookAndPay() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        String otp = call("/api/auth/otp", null, "{\"target\":\"9000000001\"}").get("demoOtp").asText();
        String token = call("/api/auth/login", null, "{\"target\":\"9000000001\",\"otp\":\"" + otp + "\"}").get("token").asText();

        JsonNode found = call("/api/voice", token,
                "{\"text\":\"show public chargers within 10 km\",\"lang\":\"en-IN\",\"lat\":11.0168,\"lng\":76.9558}");
        long stationId = found.get("stations").get(0).get("id").asLong();

        String start = LocalDateTime.now().plusDays(1).withHour(10).withMinute(0).withNano(0).toString();
        JsonNode booking = call("/api/bookings", token,
                "{\"stationId\":" + stationId + ",\"startTime\":\"" + start + "\",\"minutes\":60}");
        JsonNode paid = call("/api/bookings/" + booking.get("id").asLong() + "/pay", token,
                "{\"method\":\"UPI\",\"upiId\":\"demo@bank\"}");
        org.junit.jupiter.api.Assertions.assertEquals("CONFIRMED", paid.get("status").asText());
        org.junit.jupiter.api.Assertions.assertTrue(paid.get("qrImage").asText().startsWith("data:image/png"));

        mvc.perform(get("/api/bookings").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].code").value(booking.get("code").asText()));
    }
}
