package dev.linkloom;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=${TEST_DATABASE_URL:jdbc:h2:mem:linkloom-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
    "spring.datasource.username=${TEST_DATABASE_USER:sa}",
    "spring.datasource.password=${TEST_DATABASE_PASSWORD:}",
    "app.demo-enabled=false"
})
@AutoConfigureMockMvc
class WorkspaceTest {
    private static final Instant START = Instant.parse("2026-06-06T12:00:00Z");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestClock clock;
    @Autowired JdbcTemplate jdbc;

    @TestConfiguration
    static class TimeConfig {
        @Bean @Primary TestClock testClock() { return new TestClock(); }
    }

    static final class TestClock extends Clock {
        volatile Instant now = START;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }

    @BeforeEach
    void resetTime() { clock.now = START; }

    private MockHttpSession account(String name) throws Exception {
        String email = name + "-" + java.util.UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("name", name, "email", email, "password", "example-password"))))
            .andExpect(status().isCreated());
        return (MockHttpSession) mvc.perform(post("/api/login").with(csrf())
            .param("email", email).param("password", "example-password"))
            .andExpect(status().isNoContent()).andReturn().getRequest().getSession(false);
    }

    private String newCode(String prefix) {
        return prefix + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
    }

    private void create(MockHttpSession session, String code, boolean expiring) throws Exception {
        Map<String, Object> body = new java.util.HashMap<>(Map.of("destination", "https://example.com/guide",
            "title", "Project guide", "code", code));
        if (expiring) body.put("expiresAt", START.plusSeconds(60).toString());
        mvc.perform(post("/api/links").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(body))).andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void rejectsUnauthenticatedRequestsAndMissingCsrfToken() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/session")).andExpect(status().isOk()).andExpect(jsonPath("$.csrfToken").isString());
        mvc.perform(post("/api/links").session(account("csrf")).contentType(MediaType.APPLICATION_JSON)
            .content("{}")).andExpect(status().isForbidden());
    }

    @Test
    void keepsAliasesUniqueAndManagementPrivate() throws Exception {
        MockHttpSession owner = account("owner");
        MockHttpSession other = account("other");
        String code = newCode("private");
        create(owner, code, false);
        mvc.perform(post("/api/links").session(other).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("destination", "https://example.com", "code", code.toUpperCase()))))
            .andExpect(status().isConflict());
        mvc.perform(get("/api/links/{code}/analytics", code).session(other)).andExpect(status().isNotFound());
        mvc.perform(patch("/api/links/{code}", code).session(other).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"enabled\":false}")).andExpect(status().isNotFound());
        mvc.perform(get("/api/dashboard").session(other)).andExpect(jsonPath("$.stats.totalLinks").value(0));
    }

    @Test
    void tracksRedirectsAndEnforcesExpirationAndPause() throws Exception {
        MockHttpSession owner = account("redirect");
        String code = newCode("expires");
        create(owner, code, true);
        mvc.perform(head("/r/{code}", code)).andExpect(status().isFound());
        mvc.perform(get("/r/{code}", code)).andExpect(status().isFound())
            .andExpect(redirectedUrl("https://example.com/guide")).andExpect(header().string("Cache-Control", "no-store"));
        clock.now = START.plusSeconds(60);
        mvc.perform(get("/r/{code}", code)).andExpect(status().isGone());
        mvc.perform(get("/api/links/{code}/analytics", code).session(owner).param("days", "30"))
            .andExpect(jsonPath("$.days").value(30)).andExpect(jsonPath("$.periodClicks").value(1))
            .andExpect(jsonPath("$.series[29].clicks").value(1)).andExpect(jsonPath("$.link.status").value("expired"));
        mvc.perform(patch("/api/links/{code}", code).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"enabled\":false,\"changeExpiration\":true}")).andExpect(status().isOk());
        mvc.perform(get("/r/{code}", code)).andExpect(status().isGone());
        mvc.perform(patch("/api/links/{code}", code).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"enabled\":true}")).andExpect(status().isOk());
        mvc.perform(get("/r/{code}", code)).andExpect(status().isFound());
        mvc.perform(get("/api/dashboard").session(owner).param("q", "project").param("status", "active"))
            .andExpect(jsonPath("$.matchingLinks").value(1)).andExpect(jsonPath("$.stats.totalClicks").value(2));
    }

    @Test
    void countsConcurrentFirstDayRedirectsExactlyOnceEach() throws Exception {
        int requests = 12;
        MockHttpSession owner = account("concurrent");
        String code = newCode("parallel");
        create(owner, code, false);
        List<Callable<Integer>> pageOpens = new ArrayList<>();
        for (int index = 0; index < requests; index++) {
            pageOpens.add(() -> mvc.perform(get("/r/{code}", code)).andReturn().getResponse().getStatus());
        }
        try (var executor = Executors.newFixedThreadPool(6)) {
            for (var response : executor.invokeAll(pageOpens)) assertThat(response.get()).isEqualTo(302);
        }
        mvc.perform(get("/api/links/{code}/analytics", code).session(owner))
            .andExpect(jsonPath("$.link.clicks").value(requests)).andExpect(jsonPath("$.series[6].clicks").value(requests));
    }

    @Test
    void blocksRedirectsAndPreventsOwnersFromReenablingModeratedLinks() throws Exception {
        MockHttpSession owner = account("moderation");
        String code = newCode("blocked");
        create(owner, code, false);
        jdbc.update("UPDATE links SET blocked = TRUE WHERE code = ?", code);
        mvc.perform(get("/r/{code}", code)).andExpect(status().isGone());
        mvc.perform(patch("/api/links/{code}", code).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"enabled\":true}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/dashboard").session(owner).param("status", "blocked"))
            .andExpect(jsonPath("$.stats.activeLinks").value(0))
            .andExpect(jsonPath("$.links[0].status").value("blocked"))
            .andExpect(jsonPath("$.links[0].clicks").value(0));
    }

    @Test
    void validatesDestinationsAndGeneratesAnAlias() throws Exception {
        MockHttpSession owner = account("validation");
        mvc.perform(post("/api/links").session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"ftp://example.com/file\"}")).andExpect(status().isBadRequest());
        String result = mvc.perform(post("/api/links").session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"destination\":\"https://example.com\"}")).andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(result).get("code").asText()).matches("[a-z0-9]{7}");
    }
}
