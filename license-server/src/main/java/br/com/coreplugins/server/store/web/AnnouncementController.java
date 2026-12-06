package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.AnnouncementService;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/store"})
public class AnnouncementController {
   private final AnnouncementService announcements;

   public AnnouncementController(AnnouncementService announcements) {
      this.announcements = announcements;
   }

   @GetMapping({"/announcements"})
   public ResponseEntity live() {
      return ((ResponseEntity.BodyBuilder)ResponseEntity.ok().cacheControl(CacheControl.maxAge(60L, TimeUnit.SECONDS).cachePublic())).body(this.announcements.publicLive());
   }
}
