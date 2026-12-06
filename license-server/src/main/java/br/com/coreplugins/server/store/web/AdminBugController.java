package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.BugReportService;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/admin/bugs"})
public class AdminBugController {
   private final BugReportService bugs;

   public AdminBugController(BugReportService bugs) {
      this.bugs = bugs;
   }

   @GetMapping
   public List list(@RequestParam(value = "status",required = false) String status) {
      return this.bugs.adminList(status);
   }

   @PutMapping({"/{id}"})
   public BugReportService.AdminBugView update(@PathVariable Long id, @RequestBody UpdateReq r) {
      return this.bugs.adminUpdate(id, r.status(), r.adminNote());
   }

   @DeleteMapping({"/{id}"})
   public Map delete(@PathVariable Long id) {
      this.bugs.adminDelete(id);
      return Map.of("ok", true);
   }

   @GetMapping({"/{id}/attachments/{attachmentId}"})
   public ResponseEntity attachment(@PathVariable Long id, @PathVariable Long attachmentId) {
      return BugReportController.download(this.bugs.adminAttachment(id, attachmentId));
   }

   public static record UpdateReq(String status, String adminNote) {
   }
}
