package br.com.coreplugins.server.store.repo;

import java.util.Collection;
import java.util.List;
import br.com.coreplugins.server.store.model.BugAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BugAttachmentRepository extends JpaRepository<BugAttachment, Long> {
   @Query("select a.reportId, a.id, a.fileName, a.contentType, a.sizeBytes from BugAttachment a where a.reportId in :ids order by a.id")
   List<Object[]> findMeta(@Param("ids") Collection<Long> ids);

   @Query("select a.fileName, a.contentType, a.data from BugAttachment a where a.id = :id and a.reportId = :reportId")
   List<Object[]> findContent(@Param("reportId") Long reportId, @Param("id") Long id);

   @Modifying
   @Query("delete from BugAttachment a where a.reportId = :reportId")
   void deleteByReportId(@Param("reportId") Long reportId);
}
