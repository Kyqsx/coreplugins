package br.com.coreplugins.server.store.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class LoginRateLimiter {
   private static final int MAX = 8;
   private static final long WINDOW_MILLIS = 600000L;
   private final Map<String, Deque<Long>> hits = new HashMap<>();

   public boolean allow(String key) {
      return this.allow(key, 8);
   }

   public synchronized boolean allow(String key, int max) {
      long now = System.currentTimeMillis();
      Deque<Long> q = this.hits.computeIfAbsent(key, (k) -> new ArrayDeque<>());

      while(!q.isEmpty() && now - (Long)q.peekFirst() > 600000L) {
         q.pollFirst();
      }

      if (q.size() >= max) {
         return false;
      } else {
         q.addLast(now);
         if (this.hits.size() > 10000) {
            this.hits.entrySet().removeIf((e) -> e.getValue().isEmpty() || now - e.getValue().peekLast() > 600000L);
         }

         return true;
      }
   }

   public synchronized boolean blocked(String key) {
      Deque<Long> q = (Deque)this.hits.get(key);
      if (q == null) {
         return false;
      } else {
         long now = System.currentTimeMillis();

         while(!q.isEmpty() && now - (Long)q.peekFirst() > 600000L) {
            q.pollFirst();
         }

         return q.size() >= 8;
      }
   }

   public synchronized int count(String key) {
      Deque<Long> q = (Deque)this.hits.get(key);
      if (q == null) {
         return 0;
      } else {
         long now = System.currentTimeMillis();

         while(!q.isEmpty() && now - (Long)q.peekFirst() > 600000L) {
            q.pollFirst();
         }

         return q.size();
      }
   }

   public synchronized void reset(String key) {
      this.hits.remove(key);
   }
}
