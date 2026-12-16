package dev.linkloom;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import static dev.linkloom.LinkModels.Link;

@Component
@ConditionalOnProperty(name = "app.demo-enabled", havingValue = "true")
class DemoData implements ApplicationRunner {
    private static final String[] CODES = {"design-kit", "spring-notes", "portfolio", "june-launch"};
    private static final String[] TITLES = {"Design system", "Spring Boot reference", "Developer portfolio", "Product launch"};
    private static final String[] URLS = {"https://www.figma.com/community", "https://docs.spring.io/spring-boot/",
        "https://github.com/topics/developer-portfolio", "https://www.producthunt.com/"};
    private static final int[][] TRENDS = {
        {107, 175, 139, 228, 164, 263, 211},
        {28, 57, 42, 65, 44, 85, 67},
        {37, 22, 56, 39, 91, 53, 68},
        {12, 27, 23, 34, 15, 25, 18}
    };

    private final Accounts accounts;
    private final LinkRepository links;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    DemoData(Accounts accounts, LinkRepository links, JdbcTemplate jdbc, Clock clock) {
        this.accounts = accounts;
        this.links = links;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM accounts WHERE email = ?", Integer.class, Accounts.DEMO_EMAIL);
        if (existing != null && existing > 0) return;

        accounts.create(Accounts.DEMO_EMAIL, "Alex Morgan", "linkloom-demo-2026");
        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock);
        for (int index = 0; index < CODES.length; index++) {
            int[] trend = TRENDS[index];
            links.insert(Accounts.DEMO_EMAIL, new Link(CODES[index], TITLES[index], URLS[index],
                now.minus(10L + index * 3, ChronoUnit.DAYS), null, index != 3, false, Arrays.stream(trend).sum()));
            for (int day = 0; day < trend.length; day++) {
                jdbc.update("INSERT INTO link_daily(code, redirect_day, clicks) VALUES (?, ?, ?)",
                    CODES[index], today.minusDays(trend.length - 1L - day), trend[day]);
            }
        }
    }
}
