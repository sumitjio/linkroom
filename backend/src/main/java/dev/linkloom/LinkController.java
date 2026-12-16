package dev.linkloom;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.security.Principal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static dev.linkloom.LinkModels.*;

@RestController
class LinkController {
    private final LinkService links;

    LinkController(LinkService links) {
        this.links = links;
    }

    @GetMapping("/api/dashboard")
    Dashboard dashboard(Principal owner, @RequestParam(defaultValue = "") @Size(max = 150) String q,
                        @RequestParam(defaultValue = "all") @Pattern(regexp = "all|active|paused|expired|blocked") String status,
                        @RequestParam(defaultValue = "1") @Min(1) int page,
                        @RequestParam(defaultValue = "7") int days) {
        return links.dashboard(owner.getName(), q, status, page, validDays(days));
    }

    @PostMapping("/api/links")
    @ResponseStatus(HttpStatus.CREATED)
    LinkView create(Principal owner, @Valid @RequestBody Create input) {
        return links.create(owner.getName(), input);
    }

    @PatchMapping("/api/links/{code}")
    LinkView update(Principal owner, @PathVariable String code, @Valid @RequestBody Update input) {
        return links.update(owner.getName(), code, input);
    }

    @GetMapping("/api/links/{code}/analytics")
    Analytics analytics(Principal owner, @PathVariable String code, @RequestParam(defaultValue = "7") int days) {
        return links.analytics(owner.getName(), code, validDays(days));
    }

    @GetMapping("/r/{code}")
    ResponseEntity<Void> redirect(@PathVariable String code, HttpServletRequest request) {
        URI destination = links.redirect(code, "GET".equals(request.getMethod()));
        return ResponseEntity.status(HttpStatus.FOUND).location(destination).cacheControl(CacheControl.noStore()).build();
    }

    private static int validDays(int days) {
        if (days != 7 && days != 30) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a 7-day or 30-day window.");
        }
        return days;
    }
}
