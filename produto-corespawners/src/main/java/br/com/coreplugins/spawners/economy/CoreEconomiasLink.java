package br.com.coreplugins.spawners.economy;

import br.com.coreplugins.api.ProductPlugin;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class CoreEconomiasLink {
   public static final String PRODUCT_NAME = "coreEconomias";
   private final Logger logger;
   private final boolean debug;
   private volatile ProductPlugin product;
   private volatile Object service;
   private volatile Object currencyManager;
   private volatile Method svcGet;
   private volatile Method svcAdd;
   private volatile Method svcTryRemove;
   private volatile Method mgrGet;
   private volatile Method mgrAll;
   private volatile Method curId;
   private volatile Method curFormat;
   private volatile Method curUnit;
   private volatile Method curPlural;
   private boolean warnedStructure;

   public CoreEconomiasLink(Logger logger, boolean debug) {
      this.logger = logger;
      this.debug = debug;
   }

   public synchronized boolean ready() {
      ProductPlugin p = this.product;
      return p != null && p.isEnabled() && this.service != null ? true : this.bind();
   }

   private boolean bind() {
      this.product = null;
      this.service = null;
      this.currencyManager = null;
      ProductPlugin found = this.find();
      if (found == null) {
         return false;
      } else {
         try {
            Object svc = invokeNoArgs(found, "getService");
            Object mgr = invokeNoArgs(found, "getCurrencies");
            if (svc != null && mgr != null) {
               Method[] sm = svc.getClass().getMethods();
               this.svcGet = method(sm, "get", 2, UUID.class);
               this.svcAdd = method(sm, "add", 3, UUID.class);
               this.svcTryRemove = method(sm, "tryRemove", 3, UUID.class);
               Method[] mm = mgr.getClass().getMethods();
               this.mgrGet = method(mm, "get", 1, String.class);
               this.mgrAll = method(mm, "all", 0, (Class)null);
               if (this.svcGet != null && this.svcAdd != null && this.svcTryRemove != null && this.mgrGet != null && this.mgrAll != null) {
                  this.product = found;
                  this.service = svc;
                  this.currencyManager = mgr;
                  return true;
               } else {
                  this.warnStructure("métodos esperados não encontrados no coreEconomias (versão incompatível?)");
                  return false;
               }
            } else {
               return false;
            }
         } catch (Throwable t) {
            this.warnStructure("falha ao ligar com o coreEconomias: " + t);
            if (this.debug) {
               this.logger.log(Level.WARNING, "Detalhes", t);
            }

            return false;
         }
      }
   }

   private void warnStructure(String msg) {
      if (!this.warnedStructure) {
         this.warnedStructure = true;
         this.logger.warning("[economia] " + msg + ". Vou usar Vault/PlayerPoints se existirem.");
      }

   }

   private ProductPlugin find() {
      try {
         Field f = ProductPlugin.class.getDeclaredField("INSTANCES");
         f.setAccessible(true);
         Object map = f.get((Object)null);
         if (!(map instanceof Map)) {
            return null;
         }

         for(Object v : ((Map)map).values()) {
            if (v instanceof ProductPlugin) {
               ProductPlugin pp = (ProductPlugin)v;
               if ("coreEconomias".equalsIgnoreCase(pp.getName()) && pp.isEnabled()) {
                  return pp;
               }
            }
         }
      } catch (Throwable t) {
         this.warnStructure("não consegui ler o registro de produtos do loader (" + t + ")");
      }

      return null;
   }

   private void ensureCurMethods(Object currency) {
      if (this.curId == null || this.curFormat == null || this.curUnit == null || this.curPlural == null) {
         Method[] cm = currency.getClass().getMethods();
         this.curId = method(cm, "getId", 0, (Class)null);
         this.curFormat = method(cm, "format", 1, Double.TYPE);
         this.curUnit = method(cm, "unit", 1, Double.TYPE);
         this.curPlural = method(cm, "getPlural", 0, (Class)null);
      }
   }

   private static Object invokeNoArgs(Object target, String name) throws Exception {
      Method m = target.getClass().getMethod(name);
      return m.invoke(target);
   }

   private static Method method(Method[] methods, String name, int params, Class firstParam) {
      for(Method m : methods) {
         if (m.getName().equals(name) && m.getParameterTypes().length == params && (firstParam == null || m.getParameterTypes()[0] == firstParam)) {
            return m;
         }
      }

      return null;
   }

   public List<String> currencyIds() {
      List<String> ids = new ArrayList();
      if (!this.ready()) {
         return ids;
      } else {
         try {
            Collection<?> all = (Collection)this.mgrAll.invoke(this.currencyManager);
            if (all != null) {
               for(Object c : all) {
                  this.ensureCurMethods(c);
                  if (this.curId != null) {
                     ids.add(String.valueOf(this.curId.invoke(c)).toLowerCase(Locale.ROOT));
                  }
               }
            }
         } catch (Throwable t) {
            this.logError(t);
         }

         return ids;
      }
   }

   public Object currency(String id) {
      if (!this.ready()) {
         return null;
      } else {
         try {
            return this.mgrGet.invoke(this.currencyManager, id);
         } catch (Throwable t) {
            this.logError(t);
            return null;
         }
      }
   }

   public double get(UUID player, Object currency) {
      try {
         Object r = this.svcGet.invoke(this.service, player, currency);
         return r instanceof Number ? ((Number)r).doubleValue() : (double)0.0F;
      } catch (Throwable t) {
         this.logError(t);
         return (double)0.0F;
      }
   }

   public boolean add(UUID player, Object currency, double amount) {
      try {
         return Boolean.TRUE.equals(this.svcAdd.invoke(this.service, player, currency, amount));
      } catch (Throwable t) {
         this.logError(t);
         return false;
      }
   }

   public String tryRemove(UUID player, Object currency, double amount) {
      try {
         Object r = this.svcTryRemove.invoke(this.service, player, currency, amount);
         return r == null ? "ERROR" : ((Enum)r).name();
      } catch (Throwable t) {
         this.logError(t);
         return "ERROR";
      }
   }

   public String format(Object currency, double amount) {
      try {
         this.ensureCurMethods(currency);
         String value = String.valueOf(this.curFormat.invoke(currency, amount));
         String unit = String.valueOf(this.curUnit.invoke(currency, amount));
         return value + " " + unit;
      } catch (Throwable var6) {
         return String.valueOf(amount);
      }
   }

   public String plural(Object currency) {
      try {
         this.ensureCurMethods(currency);
         return String.valueOf(this.curPlural.invoke(currency));
      } catch (Throwable var3) {
         return "";
      }
   }

   private void logError(Throwable t) {
      if (this.debug) {
         this.logger.log(Level.WARNING, "[economia] erro ao falar com o coreEconomias", t);
      }

   }
}
