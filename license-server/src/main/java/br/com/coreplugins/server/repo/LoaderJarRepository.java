package br.com.coreplugins.server.repo;

import java.time.Instant;
import java.util.Optional;
import br.com.coreplugins.server.model.LoaderJar;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LoaderJarRepository extends JpaRepository<LoaderJar, Long> {
   Optional<Meta> findMetaById(Long id);

   @Query("select j.data from LoaderJar j where j.id = 1")
   Optional<byte[]> findData();

   public interface Meta {
      long getSizeBytes();

      String getSha256();

      Instant getUpdatedAt();
   }
}
