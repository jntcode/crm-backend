package com.crm.backend.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Small helpers shared by the auth and demo integration tests. */
public final class DemoAccountTestSupport {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private DemoAccountTestSupport() {
    }

    public static String extractToken(String responseBody) {
        return responseBody.replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");
    }

    /** Registers a throwaway account and returns its JWT. */
    public static String register(MockMvc mockMvc, String name, String email) throws Exception {
        String body = """
                {"name":"%s","email":"%s","password":"password123"}
                """.formatted(name, email);
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return extractToken(response);
    }

    /** Number of elements in a JSON array response body. */
    public static int countItems(String jsonArray) throws Exception {
        return MAPPER.readTree(jsonArray).size();
    }

    /** Value of the {@code id} field of the first element of a JSON array. */
    public static String firstId(String jsonArray) throws Exception {
        JsonNode array = MAPPER.readTree(jsonArray);
        return array.get(0).get("id").asText();
    }

    /** Values of the {@code id} field of every element of a JSON array. */
    public static java.util.List<String> allIds(String jsonArray) throws Exception {
        JsonNode array = MAPPER.readTree(jsonArray);
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (JsonNode item : array) {
            ids.add(item.get("id").asText());
        }
        return ids;
    }
}
