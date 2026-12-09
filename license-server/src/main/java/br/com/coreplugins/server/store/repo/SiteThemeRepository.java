package br.com.coreplugins.server.store.repo;

import br.com.coreplugins.server.store.model.SiteTheme;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SiteThemeRepository extends JpaRepository<SiteTheme, Long> {
}
