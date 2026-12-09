package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.ThemeService;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tema sazonal do site (público): o front consulta para saber se liga a neve. */
@RestController
@RequestMapping({"/api/store"})
public class ThemeController {
   private final ThemeService themes;

   public ThemeController(ThemeService themes) {
      this.themes = themes;
   }

   @GetMapping({"/theme"})
   public ResponseEntity<ThemeService.Theme> theme() {
      return ResponseEntity.ok().cacheControl(CacheControl.maxAge(30L, TimeUnit.SECONDS).cachePublic()).body(this.themes.get());
   }
}
