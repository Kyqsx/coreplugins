package br.com.coreplugins.server.store.repo;

import br.com.coreplugins.server.store.model.BugAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** As listagens selecionam só colunas escalares: os bytes dos anexos nunca são carregados à toa. */
public interface BugAttachmentRepository extends JpaRepository<BugAttachment, Long> {

    /** (reportId, id, fileName, contentType, sizeBytes) dos anexos dos reports informados. */
    @Query("select a.reportId, a.id, a.fileName, a.contentType, a.sizeBytes from BugAttachment a where a.reportId in :ids order by a.id")
    List<Object[]> findMeta(@Param("ids") Collection<Long> ids);

    /** (fileName, contentType, bytes) de um anexo, só se ele pertencer ao report informado. */
    @Query("select a.fileName, a.contentType, a.data from BugAttachment a where a.id = :id and a.reportId = :reportId")
    List<Object[]> findContent(@Param("reportId") Long reportId, @Param("id") Long id);

    @Modifying
    @Query("delete from BugAttachment a where a.reportId = :reportId")
    void deleteByReportId(@Param("reportId") Long reportId);
}
