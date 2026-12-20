package bd.hscsolution.catalog.transfer;

import bd.hscsolution.security.AuthPrincipal;
import bd.hscsolution.security.AuditService;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/catalog-transfer")
public class AdminCatalogTransferController {
    private final CatalogTransferService service;
    private final ObjectMapper mapper;
    private final AuditService audit;

    public AdminCatalogTransferController(CatalogTransferService service, ObjectMapper mapper, AuditService audit) {
        this.service = service; this.mapper = mapper; this.audit = audit;
    }

    @GetMapping("/filters")
    @PreAuthorize("hasAuthority('PERM_CONTENT_READ')")
    public Map<String, Object> filters(@RequestParam(required = false) UUID subjectId) {
        return service.filters(subjectId);
    }

    @GetMapping(value = "/export", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('PERM_CONTENT_READ')")
    public ResponseEntity<byte[]> export(@RequestParam UUID subjectId,
                                         @RequestParam(required = false) UUID paperId,
                                         @RequestParam(required = false) String author,
                                         @AuthenticationPrincipal AuthPrincipal principal) {
        try {
            String json = mapper.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(service.export(subjectId, paperId, author));
            String suffix = paperId == null ? "all-papers" : "paper-" + paperId.toString().substring(0, 8);
            if (author != null && !author.isBlank()) suffix += "-author";
            String filename = "hsc-catalog-" + subjectId.toString().substring(0, 8) + "-" + suffix + ".json";
            if (principal != null) {
                Map<String, Object> details = new java.util.LinkedHashMap<>();
                details.put("subjectId", subjectId.toString()); details.put("paperId", paperId == null ? null : paperId.toString());
                details.put("author", author);
                audit.record(UUID.fromString(principal.userId()), "CATALOG_DATASET_EXPORT", "CATALOG_DATASET", subjectId, null, details);
            }
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                    .body(json.getBytes(StandardCharsets.UTF_8));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to generate catalog JSON export.", e);
        }
    }

    @PostMapping(value = "/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('PERM_CONTENT_CREATE') and hasAuthority('PERM_CONTENT_EDIT')")
    public Map<String, Object> importJson(@RequestBody JsonNode snapshot,
                                          @RequestParam(defaultValue = "true") boolean dryRun,
                                          @AuthenticationPrincipal AuthPrincipal principal) {
        UUID actor = principal == null ? null : UUID.fromString(principal.userId());
        return service.importSnapshot(snapshot, dryRun, actor);
    }
}
