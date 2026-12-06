package br.com.coreplugins.server.store.repo;

import br.com.coreplugins.server.store.model.Announcement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {
}
