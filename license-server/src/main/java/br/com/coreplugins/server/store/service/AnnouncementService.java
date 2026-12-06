package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.store.model.Announcement;
import br.com.coreplugins.server.store.repo.AnnouncementRepository;
import br.com.coreplugins.server.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnnouncementService {
   public static final int MAX_MESSAGE = 200;
   public static final int MAX_PUBLIC = 5;
   private static final Set KINDS = Set.of("COUPON", "SOON", "LAUNCH", "NOTICE");
   private static final Pattern COUPON_CODE = Pattern.compile("^[A-Z0-9_-]{1,32}$");
   private static final Pattern LINK = Pattern.compile("^(#/[A-Za-z0-9\\-._~/?=&%]{0,250}|https://[^\\s<>\"']{4,280})$");
   private final AnnouncementRepository repo;

   public AnnouncementService(AnnouncementRepository repo) {
      this.repo = repo;
   }

   public List<Row> list() {
      Instant now = Instant.now();
      return this.repo.findAll(Sort.by(Direction.DESC, new String[]{"createdAt"})).stream().map((a) -> row(a, now)).toList();
   }

   public List<PublicView> publicLive() {
      Instant now = Instant.now();
      return this.repo.findAll(Sort.by(Direction.DESC, new String[]{"createdAt"})).stream().filter((a) -> a.isLive(now)).limit(5L).map((a) -> new PublicView(a.getId(), a.getKind(), a.getMessage(), a.getCouponCode(), a.getLinkLabel(), a.getLinkUrl())).toList();
   }

   @Transactional
   public Row create(Req r) {
      Announcement a = new Announcement((String)null, (String)null, (String)null, (String)null, (String)null, (Instant)null, (Instant)null);
      this.apply(a, r);
      return row((Announcement)this.repo.save(a), Instant.now());
   }

   @Transactional
   public Row update(Long id, Req r) {
      Announcement a = (Announcement)this.repo.findById(id).orElseThrow(() -> ApiException.notFound("Anúncio não encontrado."));
      this.apply(a, r);
      return row((Announcement)this.repo.save(a), Instant.now());
   }

   @Transactional
   public Row setActive(Long id, boolean active) {
      Announcement a = (Announcement)this.repo.findById(id).orElseThrow(() -> ApiException.notFound("Anúncio não encontrado."));
      a.setActive(active);
      return row((Announcement)this.repo.save(a), Instant.now());
   }

   @Transactional
   public void delete(Long id) {
      if (!this.repo.existsById(id)) {
         throw ApiException.notFound("Anúncio não encontrado.");
      } else {
         this.repo.deleteById(id);
      }
   }

   private void apply(Announcement a, Req r) {
      if (r == null) {
         throw ApiException.bad("Dados do anúncio ausentes.");
      } else {
         String kind = r.kind() == null ? "" : r.kind().trim().toUpperCase();
         if (!KINDS.contains(kind)) {
            throw ApiException.bad("Tipo de anúncio inválido.");
         } else {
            String message = r.message() == null ? "" : r.message().trim().replaceAll("\\s+", " ");
            if (!message.isEmpty() && message.length() <= 200) {
               String code = blankToNull(r.couponCode());
               if (code != null) {
                  code = code.toUpperCase();
                  if (!COUPON_CODE.matcher(code).matches()) {
                     throw ApiException.bad("Código do cupom inválido (use letras, números, - e _).");
                  }
               }

               if ("COUPON".equals(kind) && code == null) {
                  throw ApiException.bad("Anúncio de cupom precisa do código do cupom.");
               } else {
                  if (!"COUPON".equals(kind)) {
                     code = null;
                  }

                  String link = blankToNull(r.linkUrl());
                  String label = blankToNull(r.linkLabel());
                  if (link != null && !LINK.matcher(link).matches()) {
                     throw ApiException.bad("Link inválido: use uma rota do site (#/...) ou um endereço https://.");
                  } else if (label != null && label.length() > 40) {
                     throw ApiException.bad("O texto do botão pode ter até 40 caracteres.");
                  } else {
                     if (link == null) {
                        label = null;
                     } else if (label == null) {
                        label = "Ver";
                     }

                     if (r.startsAt() != null && r.endsAt() != null && !r.endsAt().isAfter(r.startsAt())) {
                        throw ApiException.bad("O fim precisa ser depois do início.");
                     } else {
                        a.set(kind, message, code, label, link, r.startsAt(), r.endsAt());
                     }
                  }
               }
            } else {
               throw ApiException.bad("A mensagem precisa ter de 1 a 200 caracteres.");
            }
         }
      }
   }

   private static String blankToNull(String s) {
      if (s == null) {
         return null;
      } else {
         String t = s.trim();
         return t.isEmpty() ? null : t;
      }
   }

   private static Row row(Announcement a, Instant now) {
      return new Row(a.getId(), a.getKind(), a.getMessage(), a.getCouponCode(), a.getLinkLabel(), a.getLinkUrl(), a.getStartsAt(), a.getEndsAt(), a.isActive(), a.isLive(now), a.getCreatedAt());
   }

   public static record Req(String kind, String message, String couponCode, String linkLabel, String linkUrl, Instant startsAt, Instant endsAt) {
   }

   public static record Row(Long id, String kind, String message, String couponCode, String linkLabel, String linkUrl, Instant startsAt, Instant endsAt, boolean active, boolean live, Instant createdAt) {
   }

   public static record PublicView(Long id, String kind, String message, String couponCode, String linkLabel, String linkUrl) {
   }
}
