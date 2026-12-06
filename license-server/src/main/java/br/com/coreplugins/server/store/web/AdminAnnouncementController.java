package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.AnnouncementService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/admin/announcements"})
public class AdminAnnouncementController {
   private final AnnouncementService announcements;

   public AdminAnnouncementController(AnnouncementService announcements) {
      this.announcements = announcements;
   }

   @GetMapping
   public List list() {
      return this.announcements.list();
   }

   @PostMapping
   public AnnouncementService.Row create(@RequestBody AnnouncementService.Req r) {
      return this.announcements.create(r);
   }

   @PutMapping({"/{id}"})
   public AnnouncementService.Row update(@PathVariable Long id, @RequestBody AnnouncementService.Req r) {
      return this.announcements.update(id, r);
   }

   @PutMapping({"/{id}/active"})
   public AnnouncementService.Row active(@PathVariable Long id, @RequestBody ActiveReq r) {
      return this.announcements.setActive(id, Boolean.TRUE.equals(r.active()));
   }

   @DeleteMapping({"/{id}"})
   public Map delete(@PathVariable Long id) {
      this.announcements.delete(id);
      return Map.of("ok", true);
   }

   public static record ActiveReq(Boolean active) {
   }
}
