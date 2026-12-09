package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.ThemeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Painel admin: ativa o Modo Natal (protegido pelo AdminAuthFilter, como todo /api/admin). */
@RestController
@RequestMapping({"/api/admin"})
public class AdminThemeController {
   private final ThemeService themes;

   public AdminThemeController(ThemeService themes) {
      this.themes = themes;
   }

   @GetMapping({"/theme"})
   public ThemeService.Theme get() {
      return this.themes.get();
   }

   @PutMapping({"/theme"})
   public ThemeService.Theme put(@RequestBody ThemeReq r) {
      return this.themes.update(Boolean.TRUE.equals(r.christmas()), r.snowIntensity(), r.nightSky());
   }

   public record ThemeReq(Boolean christmas, Integer snowIntensity, Boolean nightSky) {
   }
}
