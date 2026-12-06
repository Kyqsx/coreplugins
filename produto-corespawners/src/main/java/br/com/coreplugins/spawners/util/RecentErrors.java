package br.com.coreplugins.spawners.util;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

public final class RecentErrors extends Handler {
   private final int max;
   private final LinkedList items = new LinkedList();

   public RecentErrors(int max) {
      this.max = Math.max(1, max);
      this.setLevel(Level.WARNING);
   }

   public void publish(LogRecord r) {
      if (r != null && r.getLevel().intValue() >= Level.WARNING.intValue()) {
         StringBuilder sb = new StringBuilder();
         String msg = r.getMessage();
         sb.append(msg == null ? "" : msg);
         Throwable t = r.getThrown();
         if (t != null) {
            sb.append(" [").append(t.getClass().getSimpleName());
            if (t.getMessage() != null) {
               sb.append(": ").append(t.getMessage());
            }

            sb.append(']');
         }

         String text = sb.toString();
         if (text.length() > 220) {
            text = text.substring(0, 217) + "...";
         }

         synchronized(this.items) {
            this.items.addFirst(new Item(r.getMillis(), r.getLevel(), text));

            while(this.items.size() > this.max) {
               this.items.removeLast();
            }

         }
      }
   }

   public List recent() {
      synchronized(this.items) {
         return new ArrayList(this.items);
      }
   }

   public int count() {
      synchronized(this.items) {
         return this.items.size();
      }
   }

   public void flush() {
   }

   public void close() {
      synchronized(this.items) {
         this.items.clear();
      }
   }

   public static final class Item {
      public final long time;
      public final Level level;
      public final String text;

      Item(long time, Level level, String text) {
         this.time = time;
         this.level = level;
         this.text = text;
      }
   }
}
