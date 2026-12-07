package com.crm.backend.demo;

import com.crm.backend.auth.DemoAccountTestSupport;
import com.crm.backend.auth.User;
import com.crm.backend.auth.UserRepository;
import com.crm.backend.lead.Lead;
import com.crm.backend.lead.LeadRepository;
import java.time.LocalDateTime;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers the public demo experience end to end: credential-free entry,
 * realistic seeded data, isolation from real accounts, the reset mechanism
 * and the read-only guard on the shared demo account.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DemoAuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LeadRepository leadRepository;

    private String demoToken() throws Exception {
        return DemoAccountTestSupport.extractToken(mockMvc.perform(post("/api/auth/demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demo").value(true))
                .andExpect(jsonPath("$.email").value(DemoAccountService.DEMO_EMAIL))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString());
    }

    @Test
    void demoEntryCreatesAccountAndSeedsRealisticDataWithoutCredentials() throws Exception {
        String token = demoToken();

        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(5))));

        mockMvc.perform(get("/api/leads").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(10))));

        mockMvc.perform(get("/api/companies").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(3))));

        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(4))));

        mockMvc.perform(get("/api/activities").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(4))));

        mockMvc.perform(get("/api/emails").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(3))));
    }

    @Test
    void demoDashboardChartsHaveMeaningfulValues() throws Exception {
        String token = demoToken();

        // Pipeline covers multiple stages so the donut/funnel render.
        mockMvc.perform(get("/api/dashboard/pipeline-breakdown")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.won", greaterThan(0)));

        // Won deals are seeded across recent months for the revenue chart.
        mockMvc.perform(get("/api/dashboard/revenue")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[5].revenue", greaterThan(0.0)));

        mockMvc.perform(get("/api/dashboard/stats")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers", greaterThan(5)));
    }

    @Test
    void demoDataIsInvisibleToRealAccounts() throws Exception {
        String token = demoToken();
        String otherToken = DemoAccountTestSupport.register(mockMvc,
                "Isolated User", "iso-" + System.nanoTime() + "@example.com");

        // A real account sees an empty workspace, never the demo dataset.
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/leads").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/dashboard/stats").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(0));

        // And the demo session never leaks the other direction either: the
        // demo only ever returns rows owned by the demo user (the repository
        // layer scopes every query by owner).
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").exists());
    }

    @Test
    void demoResetRestoresPristineDatasetAfterVisitorChanges() throws Exception {
        String token = demoToken();

        MvcResult before = mockMvc.perform(get("/api/customers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        int originalCount = DemoAccountTestSupport.countItems(
                before.getResponse().getContentAsString());

        // A visitor deletes a contact and adds their own.
        String firstId = DemoAccountTestSupport.firstId(
                before.getResponse().getContentAsString());
        mockMvc.perform(delete("/api/customers/" + firstId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Visitor Junk\",\"email\":\"junk@example.com\",\"phone\":\"+1 555 000 0000\"}"))
                .andExpect(status().isOk());

        String resetToken = DemoAccountTestSupport.extractToken(
                mockMvc.perform(post("/api/auth/demo/reset")
                                .header("Authorization", "Bearer " + token))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.demo").value(true))
                        .andReturn().getResponse().getContentAsString());

        mockMvc.perform(get("/api/customers")
                        .header("Authorization", "Bearer " + resetToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(originalCount)));
    }

    @Test
    void demoAccountIsReadOnly() throws Exception {
        String token = demoToken();

        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"x\",\"newPassword\":\"newpassword1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("The demo account cannot change its password"));

        mockMvc.perform(put("/api/auth/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked\",\"email\":\"hijacked@example.com\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("The demo account cannot change its profile"));
    }

    @Test
    void demoResetRequiresTheDemoAccount() throws Exception {
        String userToken = DemoAccountTestSupport.register(mockMvc,
                "Reset Attempt", "reset-" + System.nanoTime() + "@example.com");

        mockMvc.perform(post("/api/auth/demo/reset")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Only the demo account can reset demo data"));
    }

    @Test
    void demoResetRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/auth/demo/reset"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Authentication required"));
    }

    @Test
    void demoEntryRefreshesDatasetThatAgedOutOfTheCurrentMonth() throws Exception {
        String token = demoToken();

        // Age every lead into a previous month, simulating a demo seeded weeks
        // ago: the current-month revenue bucket would otherwise stay empty.
        User demo = userRepository.findByEmail(DemoAccountService.DEMO_EMAIL).orElseThrow();
        LocalDateTime agedDate = YearMonth.now().minusMonths(1).atDay(15).atStartOfDay();
        for (Lead lead : leadRepository.findByUserIdOrderByIdDesc(demo.getId())) {
            lead.setCreatedAt(agedDate);
            leadRepository.save(lead);
        }

        // The next visitor entry re-seeds, so the dashboard is meaningful again.
        String refreshed = demoToken();

        mockMvc.perform(get("/api/dashboard/revenue").header("Authorization", "Bearer " + refreshed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[5].revenue", greaterThan(0.0)));
    }

    @Test
    void demoEntryKeepsDatasetWhenVisitorEmptiedThePipeline() throws Exception {
        String token = demoToken();

        // A visitor clears the whole pipeline themselves.
        MvcResult before = mockMvc.perform(get("/api/leads")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        for (String id : DemoAccountTestSupport.allIds(before.getResponse().getContentAsString())) {
            mockMvc.perform(delete("/api/leads/" + id)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isNoContent());
        }

        // Logging in again must NOT silently restore data the visitor removed.
        mockMvc.perform(post("/api/auth/demo"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/leads").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Restore the shared dataset for the remaining tests.
        mockMvc.perform(post("/api/auth/demo/reset")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void reservedDemoEmailCannotBeRegistered() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sneaky\",\"email\":\"demo@example.com\",\"password\":\"password123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("This email address is reserved"));
    }

    @Test
    void demoLoginIsIdempotentAcrossVisitors() throws Exception {
        String first = demoToken();
        String second = demoToken();

        // Two visitors share the same account and dataset.
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(5))));

        // ...and the dataset is never double-seeded.
        MvcResult result = mockMvc.perform(get("/api/customers")
                        .header("Authorization", "Bearer " + first))
                .andExpect(status().isOk())
                .andReturn();
        int count = DemoAccountTestSupport.countItems(result.getResponse().getContentAsString());
        org.junit.jupiter.api.Assertions.assertTrue(count <= 12,
                "Demo seeding should stay idempotent, found " + count + " contacts");
    }
}
