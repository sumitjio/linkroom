package dev.linkloom;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

final class LinkModels {
    private LinkModels() {}

    record Create(@NotBlank @Size(max = 2048) String destination, @Size(max = 100) String title,
                  @Size(max = 32) String code, Instant expiresAt) {}
    record Update(@NotNull Boolean enabled, Instant expiresAt,
                  boolean changeExpiration, @Size(max = 100) String title) {}
    record Link(String code, String title, String destination, Instant createdAt,
                Instant expiresAt, boolean enabled, boolean blocked, long clicks) {
        String status(Instant now) {
            if (blocked) return "blocked";
            if (expiresAt != null && !expiresAt.isAfter(now)) return "expired";
            return enabled ? "active" : "paused";
        }
    }
    record LinkView(String code, String title, String destination, Instant createdAt,
                    Instant expiresAt, boolean enabled, long clicks, String status) {
        static LinkView of(Link link, Instant now) {
            return new LinkView(link.code(), link.title(), link.destination(), link.createdAt(),
                link.expiresAt(), link.enabled(), link.clicks(), link.status(now));
        }
    }
    record Day(LocalDate date, long clicks) {}
    record Stats(long totalLinks, long activeLinks, long totalClicks, long periodClicks) {}
    record Dashboard(Stats stats, List<Day> series, List<LinkView> links, long matchingLinks,
                     int page, int pageSize, int days) {}
    record Analytics(LinkView link, List<Day> series, long periodClicks, int days) {}
}
