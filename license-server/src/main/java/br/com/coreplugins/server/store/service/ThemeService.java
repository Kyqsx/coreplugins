package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.store.model.SiteTheme;
import br.com.coreplugins.server.store.repo.SiteThemeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Liga/desliga o "Modo Natal" do site. A leitura é pública; a escrita só pelo painel admin. */
@Service
public class ThemeService {
   private final SiteThemeRepository themes;

   public ThemeService(SiteThemeRepository themes) {
      this.themes = themes;
   }

   @Transactional(readOnly = true)
   public Theme get() {
      return toView(this.themes.findById(SiteTheme.ID).orElseGet(SiteTheme::new));
   }

   @Transactional
   public Theme update(boolean christmas, Integer snowIntensity, Boolean nightSky) {
      SiteTheme t = this.themes.findById(SiteTheme.ID).orElseGet(SiteTheme::new);
      t.setChristmas(christmas);
      t.setSnowIntensity(snowIntensity == null ? 3 : Math.max(1, Math.min(3, snowIntensity)));
      t.setNightSky(nightSky == null || nightSky);
      return toView(this.themes.save(t));
   }

   private static Theme toView(SiteTheme t) {
      return new Theme(t.isChristmas(), t.getSnowIntensity(), t.isNightSky());
   }

   public record Theme(boolean christmas, int snowIntensity, boolean nightSky) {
   }
}
