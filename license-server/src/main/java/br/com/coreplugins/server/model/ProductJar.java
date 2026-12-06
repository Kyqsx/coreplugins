package br.com.coreplugins.server.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(
   name = "product_jars"
)
public class ProductJar {
   @Id
   private Long id;
   @OneToOne(
      fetch = FetchType.LAZY,
      optional = false
   )
   @MapsId
   @JoinColumn(
      name = "id"
   )
   @OnDelete(
      action = OnDeleteAction.CASCADE
   )
   private ProductVersion version;
   @Column(
      nullable = false,
      columnDefinition = "bytea"
   )
   private byte[] data;

   protected ProductJar() {
   }

   public ProductJar(ProductVersion version, byte[] data) {
      this.version = version;
      this.data = data;
   }

   public Long getId() {
      return this.id;
   }

   public byte[] getData() {
      return this.data;
   }

   public void setData(byte[] data) {
      this.data = data;
   }
}
