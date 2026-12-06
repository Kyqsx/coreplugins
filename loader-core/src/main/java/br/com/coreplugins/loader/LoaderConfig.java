package br.com.coreplugins.loader;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public final class LoaderConfig {
   private static final String RESOURCE = "/pluginstore.properties";
   private final String apiUrl;
   private final int checkIntervalMinutes;
   private final int retryIntervalSeconds;
   private final int timeoutSeconds;
   private final boolean shutdownOnDenied;
   private final int deniedGraceMinutes;
   private final boolean debug;

   private LoaderConfig(Properties p) {
      this.apiUrl = p.getProperty("api-url", "").trim();
      this.checkIntervalMinutes = Math.max(1, intOf(p, "check-interval-minutes", 30));
      this.retryIntervalSeconds = Math.max(10, intOf(p, "retry-interval-seconds", 60));
      this.timeoutSeconds = Math.max(3, intOf(p, "timeout-seconds", 10));
      this.shutdownOnDenied = Boolean.parseBoolean(p.getProperty("shutdown-on-denied", "true").trim());
      this.deniedGraceMinutes = Math.max(0, intOf(p, "denied-grace-minutes", 5));
      this.debug = Boolean.getBoolean("pluginstore.debug");
   }

   public static LoaderConfig load() throws IOException {
      InputStream in = LoaderConfig.class.getResourceAsStream("/pluginstore.properties");
      if (in == null) {
         throw new IOException("pluginstore.properties ausente no jar do loader");
      } else {
         Properties p = new Properties();

         try {
            p.load(in);
         } finally {
            in.close();
         }

         return new LoaderConfig(p);
      }
   }

   private static int intOf(Properties p, String key, int def) {
      try {
         return Integer.parseInt(p.getProperty(key, String.valueOf(def)).trim());
      } catch (NumberFormatException var4) {
         return def;
      }
   }

   public String getApiUrl() {
      return this.apiUrl;
   }

   public int getCheckIntervalMinutes() {
      return this.checkIntervalMinutes;
   }

   public int getRetryIntervalSeconds() {
      return this.retryIntervalSeconds;
   }

   public int getTimeoutSeconds() {
      return this.timeoutSeconds;
   }

   public boolean isShutdownOnDenied() {
      return this.shutdownOnDenied;
   }

   public int getDeniedGraceMinutes() {
      return this.deniedGraceMinutes;
   }

   public boolean isDebug() {
      return this.debug;
   }

   public boolean isConfigured() {
      return !this.apiUrl.isEmpty() && !this.apiUrl.contains("${") && !this.apiUrl.contains("seudominio");
   }
}
