package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.store.service.AuthService;
import br.com.coreplugins.server.store.service.BugNotifier;
import br.com.coreplugins.server.store.service.BugReportService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/api/store/bugs"})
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
   public List mine(HttpServletRequest req) {
      return this.bugs.mine(this.userId(req));
   }

   @PostMapping(
      consumes = {"multipart/form-data"}
   )
   public BugReportService.BugView create(@RequestParam("title") String title, @RequestParam("description") String description, @RequestParam(value = "productId",required = false) String productId, @RequestParam(value = "platform",required = false) String platform, @RequestParam(value = "files",required = false) List files, HttpServletRequest req) throws IOException {
      Customer customer = this.auth.require(this.userId(req));
      BugReportService.BugView created = this.bugs.create(customer, title, description, productId, platform, files);
      this.notifier.newReport(customer, created);
      return created;
   }

   @GetMapping({"/{id}/attachments/{attachmentId}"})
   public ResponseEntity attachment(@PathVariable Long id, @PathVariable Long attachmentId, HttpServletRequest req) {
      return download(this.bugs.mineAttachment(this.userId(req), id, attachmentId));
   }

   private Long userId(HttpServletRequest req) {
      return (Long)req.getAttribute("coreplugins.userId");
   }

   static ResponseEntity download(BugReportService.Download d) {
      return ((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)ResponseEntity.ok().contentType(MediaType.parseMediaType(d.contentType())).header("Content-Disposition", new String[]{ContentDisposition.attachment().filename(d.fileName(), StandardCharsets.UTF_8).build().toString()})).header("X-Content-Type-Options", new String[]{"nosniff"})).cacheControl(CacheControl.noStore())).body(d.data());
   }
}
