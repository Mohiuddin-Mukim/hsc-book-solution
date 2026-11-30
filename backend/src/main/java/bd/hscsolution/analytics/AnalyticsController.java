package bd.hscsolution.analytics;

import bd.hscsolution.security.AuthPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {
    private final AnalyticsService service;
    public AnalyticsController(AnalyticsService service){this.service=service;}

    @PostMapping("/events/batch")
    public AnalyticsDtos.BatchResponse batch(@Valid @RequestBody AnalyticsDtos.BatchRequest request,
                                              @AuthenticationPrincipal AuthPrincipal p){
        return service.ingest(UUID.fromString(p.userId()),request);
    }

    @GetMapping("/admin/dashboard")
    @PreAuthorize("hasAuthority('PERM_ANALYTICS_READ')")
    public AnalyticsDtos.DashboardResponse dashboard(@RequestParam(required=false) LocalDate from,
                                                      @RequestParam(required=false) LocalDate to){
        return service.dashboard(from,to);
    }

    @PostMapping("/admin/aggregate")
    @PreAuthorize("hasAuthority('PERM_ANALYTICS_READ')")
    public int aggregate(){return service.aggregateRecent();}
}
