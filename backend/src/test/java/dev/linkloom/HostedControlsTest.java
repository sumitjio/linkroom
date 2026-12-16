package dev.linkloom;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=${TEST_DATABASE_URL:jdbc:h2:mem:linkloom-hosted;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
    "spring.datasource.username=${TEST_DATABASE_USER:sa}",
    "spring.datasource.password=${TEST_DATABASE_PASSWORD:}",
    "app.demo-enabled=false",
    "app.invite-required=true",
    "app.invite-code=test-invite-code-with-24-characters",
    "app.rate-limits=true"
})
@AutoConfigureMockMvc
class HostedControlsTest {
    @Autowired MockMvc mvc;

    @Test
    void enforcesInvitesAndLimitsRegistrationRequests() throws Exception {
        mvc.perform(get("/api/session")).andExpect(status().isOk())
            .andExpect(jsonPath("$.inviteRequired").value(true))
            .andExpect(jsonPath("$.demoEnabled").value(false)).andExpect(jsonPath("$.inviteCode").doesNotExist());
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        String account = """
            {"name":"Tester","email":"guest-%s@example.com","password":"example-password",
             "inviteCode":"%s"}
            """;
        mvc.perform(post("/api/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(account.formatted(UUID.randomUUID(), "incorrect"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(account.formatted(UUID.randomUUID(), "test-invite-code-with-24-characters")))
            .andExpect(status().isCreated());
        for (int index = 0; index < 4; index++) {
            mvc.perform(post("/api/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{}")).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "10"));
    }
}
