package br.com.coreplugins.server.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(
   name = "products"
)
public class Product {
   @Id
   @Column(
      length = 64
   )
   private String id;
   @Column(
      nullable = false
   )
   private String name;
   @Column(
      length = 1000
   )
   private String description;
   @Column(
      nullable = false
   )
   private boolean active = true;
   private String latestVersion;
   private Integer priceCents;
   private String category;
   private String command;
   @Column(
      length = 11
   )
   private String youtubeId;
   @Column(
      length = 200
   )
   private String mcVersions;

   protected Product() {
   }

   public Product(String id, String name, String description) {
      this.id = id;
      this.name = name;
      this.description = description;
   }

   public String getId() {
      return this.id;
   }

   public String getName() {
      return this.name;
   }

   public String getDescription() {
      return this.description;
   }

   public void setName(String name) {
      this.name = name;
   }

   public void setDescription(String description) {
      this.description = description;
   }

   public boolean isActive() {
      return this.active;
   }

   public void setActive(boolean active) {
      this.active = active;
   }

   public String getLatestVersion() {
      return this.latestVersion;
   }

   public void setLatestVersion(String latestVersion) {
      this.latestVersion = latestVersion;
   }

   public int getPriceCents() {
      return this.priceCents == null ? 0 : this.priceCents;
   }

   public void setPriceCents(Integer priceCents) {
      this.priceCents = priceCents;
   }

   public String getCategory() {
      return this.category;
   }

   public void setCategory(String category) {
      this.category = category;
   }

   public String getCommand() {
      return this.command;
   }

   public void setCommand(String command) {
      this.command = command;
   }

   public String getYoutubeId() {
      return this.youtubeId;
   }

   public void setYoutubeId(String youtubeId) {
      this.youtubeId = youtubeId;
   }

   public String getMcVersions() {
      return this.mcVersions;
   }

   public void setMcVersions(String mcVersions) {
      this.mcVersions = mcVersions;
   }
}
