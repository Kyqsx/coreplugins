package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.security.UserAuthFilter;
import br.com.coreplugins.server.store.service.AuthService;
import br.com.coreplugins.server.store.service.BugNotifier;
import br.com.coreplugins.server.store.service.BugReportService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Reports de bug do cliente (Área do Cliente). Exige login, como todo /api/store/** fora da lista pública. */
@RestController
@RequestMapping("/api/store/bugs")
public class BugReportController {

    private final BugReportService bugs;
    private final BugNotifier notifier;
    private final AuthService auth;

    public BugReportController(BugReportService bugs, BugNotifier notifier, AuthService auth) {
        this.bugs = bugs;
        this.notifier = notifier;
        this.auth = auth;
    }

    @GetMapping
    public List<BugReportService.BugView> mine(HttpServletRequest req) {
        return bugs.mine(userId(req));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BugReportService.BugView create(@RequestParam("title") String title,
                                           @RequestParam("description") String description,
                                           @RequestParam(value = "productId", required = false) String productId,
                                           @RequestParam(value = "platform", required = false) String platform,
                                           @RequestParam(value = "files", required = false) List<MultipartFile> files,
                                           HttpServletRequest req) throws IOException {
        var customer = auth.require(userId(req));
        BugReportService.BugView created = bugs.create(customer, title, description, productId, platform, files);
        notifier.newReport(customer, created); // depois do commit; falha de rede não afeta o report
        return created;
    }

    @GetMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> attachment(@PathVariable Long id, @PathVariable Long attachmentId,
                                             HttpServletRequest req) {
        return download(bugs.mineAttachment(userId(req), id, attachmentId));
    }

    private Long userId(HttpServletRequest req) {
        return (Long) req.getAttribute(UserAuthFilter.USER_ATTR);
    }

    /** Sempre como download, com o tipo vindo do conteúdo e sem deixar o navegador adivinhar. */
    static ResponseEntity<byte[]> download(BugReportService.Download d) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(d.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(d.data());
    }
}
