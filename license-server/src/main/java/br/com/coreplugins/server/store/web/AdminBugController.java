package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.BugReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Reports de bug no painel admin (protegido pela sessão de administrador, como todo /api/admin/**). */
@RestController
@RequestMapping("/api/admin/bugs")
public class AdminBugController {

    /** Os dois campos são opcionais: manda só o que mudou. {@code adminNote} vazio apaga a resposta. */
    public record UpdateReq(String status, String adminNote) {
    }

    private final BugReportService bugs;

    public AdminBugController(BugReportService bugs) {
        this.bugs = bugs;
    }

    @GetMapping
    public List<BugReportService.AdminBugView> list(@RequestParam(value = "status", required = false) String status) {
        return bugs.adminList(status);
    }

    @PutMapping("/{id}")
    public BugReportService.AdminBugView update(@PathVariable Long id, @RequestBody UpdateReq r) {
        return bugs.adminUpdate(id, r.status(), r.adminNote());
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        bugs.adminDelete(id);
        return Map.of("ok", true);
    }

    @GetMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> attachment(@PathVariable Long id, @PathVariable Long attachmentId) {
        return BugReportController.download(bugs.adminAttachment(id, attachmentId));
    }
}
