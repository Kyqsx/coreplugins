package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.CheckinService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/admin"})
public class AdminCheckinController {
   private final CheckinService checkin;

   public AdminCheckinController(CheckinService checkin) {
      this.checkin = checkin;
   }

   @GetMapping({"/checkin"})
   public CheckinService.Config get() {
      return this.checkin.config();
   }

   @PutMapping({"/checkin"})
   public CheckinService.Config put(@RequestBody ConfigReq r) {
      return this.checkin.updateConfig(Boolean.TRUE.equals(r.enabled()), r.rewardsCents(), r.resetOnMiss() == null || r.resetOnMiss());
   }

   public static record ConfigReq(Boolean enabled, List rewardsCents, Boolean resetOnMiss) {
   }
}
