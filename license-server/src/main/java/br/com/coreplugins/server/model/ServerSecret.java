package br.com.coreplugins.server.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(
   name = "server_secrets"
)
public class ServerSecret {
   @Id
   @Column(
      length = 64
   )
   private String name;
   @Column(
      name = "secret_value",
      nullable = false,
      columnDefinition = "text"
   )
   private String value;
   @Column(
      nullable = false
   )
   private Instant createdAt = Instant.now();

   protected ServerSecret() {
   }

   public String getName() {
      return this.name;
   }

   public String getValue() {
      return this.value;
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }
}
