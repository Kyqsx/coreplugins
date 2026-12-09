package br.com.coreplugins.server.store.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Aparência sazonal do site (linha única, id = 1). Hoje: "Modo Natal" (neve + céu noturno). */
@Entity
@Table(name = "site_theme")
public class SiteTheme {
   public static final long ID = 1L;

   @Id
   private Long id = ID;

   @Column(nullable = false)
   private boolean christmas = false;

   /** 1 = leve, 2 = média, 3 = nevasca. */
   @Column(nullable = false)
   private int snowIntensity = 3;

   @Column(nullable = false)
   private boolean nightSky = true;

   public boolean isChristmas() { return christmas; }
   public void setChristmas(boolean christmas) { this.christmas = christmas; }
   public int getSnowIntensity() { return snowIntensity; }
   public void setSnowIntensity(int snowIntensity) { this.snowIntensity = snowIntensity; }
   public boolean isNightSky() { return nightSky; }
   public void setNightSky(boolean nightSky) { this.nightSky = nightSky; }
}
