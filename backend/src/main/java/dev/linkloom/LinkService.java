package dev.linkloom;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static dev.linkloom.LinkModels.*;

@Service
class LinkService {
    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int PAGE_SIZE = 8;
    private final SecureRandom random = new SecureRandom();
    private final LinkRepository links;
    private final Clock clock;

    LinkService(LinkRepository links, Clock clock) {
        this.links = links;
        this.clock = clock;
    }

    LinkView create(String owner, Create input) {
        Instant now = clock.instant();
        URI destination = destination(input.destination());
        validateExpiration(input.expiresAt(), now);
        String title = input.title() == null || input.title().isBlank() ? destination.getHost() : input.title().strip();
        String custom = input.code() == null ? "" : input.code().strip().toLowerCase(Locale.ROOT);
        if (!custom.isEmpty() && !custom.matches("[a-z0-9][a-z0-9-]{1,30}[a-z0-9]")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Use 3–32 letters, numbers, or interior hyphens for the alias.");
        }
        for (int attempt = 0; attempt < 5; attempt++) {
            String code = custom.isEmpty() ? newCode() : custom;
            Link link = new Link(code, title.substring(0, Math.min(100, title.length())),
                destination.toASCIIString(), now, input.expiresAt(), true, false, 0);
            try {
                links.insert(owner, link);
                return LinkView.of(link, now);
            } catch (DuplicateKeyException exception) {
                if (!custom.isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "This alias is already in use.");
                }
            }
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not reserve a short URL. Try again.");
    }

    @Transactional
    public LinkView update(String owner, String code, Update input) {
        Link current = links.owned(code, owner, true).orElseThrow(LinkService::missing);
        if (current.blocked()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This link has been blocked.");
        Instant now = clock.instant();
        Instant expiresAt = input.changeExpiration() ? input.expiresAt() : current.expiresAt();
        if (input.changeExpiration()) validateExpiration(expiresAt, now);
        String title = input.title() == null || input.title().isBlank() ? current.title() : input.title().strip();
        Link updated = new Link(current.code(), title, current.destination(), current.createdAt(),
            expiresAt, input.enabled(), false, current.clicks());
        links.update(owner, updated);
        return LinkView.of(updated, now);
    }

    @Transactional
    public URI redirect(String code, boolean count) {
        Link link = links.find(code, count).orElseThrow(LinkService::missing);
        Instant now = clock.instant();
        if (!"active".equals(link.status(now))) {
            throw new ResponseStatusException(HttpStatus.GONE, "This short link is unavailable.");
        }
        if (count) links.countRedirect(code, LocalDate.ofInstant(now, clock.getZone()));
        return URI.create(link.destination());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Dashboard dashboard(String owner, String search, String status, int page, int days) {
        Instant now = clock.instant();
        List<Day> series = series(owner, null, days, now);
        Stats stats = links.stats(owner, now, totalClicks(series));
        LinkRepository.Page result = links.page(owner, search.strip().toLowerCase(Locale.ROOT), status, now,
            PAGE_SIZE, (long) (page - 1) * PAGE_SIZE);
        return new Dashboard(stats, series, result.links().stream().map(link -> LinkView.of(link, now)).toList(),
            result.total(), page, PAGE_SIZE, days);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Analytics analytics(String owner, String code, int days) {
        Instant now = clock.instant();
        Link link = links.owned(code, owner, false).orElseThrow(LinkService::missing);
        List<Day> series = series(owner, code, days, now);
        return new Analytics(LinkView.of(link, now), series, totalClicks(series), days);
    }

    private List<Day> series(String owner, String code, int days, Instant now) {
        LocalDate to = LocalDate.ofInstant(now, clock.getZone());
        LocalDate from = to.minusDays(days - 1);
        Map<LocalDate, Day> counts = links.daily(owner, code, from, to).stream()
            .collect(Collectors.toMap(Day::date, Function.identity()));
        return from.datesUntil(to.plusDays(1)).map(date -> counts.getOrDefault(date, new Day(date, 0))).toList();
    }

    private static long totalClicks(List<Day> series) {
        return series.stream().mapToLong(Day::clicks).sum();
    }

    private String newCode() {
        StringBuilder code = new StringBuilder(7);
        for (int index = 0; index < 7; index++) code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        return code.toString();
    }

    private static URI destination(String value) {
        try {
            URI uri = URI.create(value.strip());
            if (uri.getHost() != null && uri.getUserInfo() == null && uri.getPort() <= 65535
                && uri.toASCIIString().length() <= 2048
                && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // Present malformed and unsupported URLs through the same validation response.
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid HTTP or HTTPS URL without embedded credentials.");
    }

    private static void validateExpiration(Instant expiration, Instant now) {
        if (expiration != null && (!expiration.isAfter(now) || expiration.isAfter(now.plusSeconds(315576000)))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiration must be within the next ten years.");
        }
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Link not found.");
    }
}
