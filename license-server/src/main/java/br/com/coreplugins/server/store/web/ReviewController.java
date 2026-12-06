package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.ReviewService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/store/products/{productId}/reviews"})
public class ReviewController {
   private final ReviewService reviews;

   public ReviewController(ReviewService reviews) {
      this.reviews = reviews;
   }

   @GetMapping
   public ReviewService.ReviewsView list(@PathVariable String productId) {
      return this.reviews.list(productId);
   }

   @GetMapping({"/mine"})
   public ReviewService.MyReviewView mine(@PathVariable String productId, HttpServletRequest req) {
      return this.reviews.mine(this.userId(req), productId);
   }

   @PutMapping({"/mine"})
   public ReviewService.MineView save(@PathVariable String productId, @RequestBody ReviewReq body, HttpServletRequest req) {
      if (body != null && body.rating() != null) {
         return this.reviews.save(this.userId(req), productId, body.rating(), body.comment());
      } else {
         throw new IllegalArgumentException("Escolha de 1 a 5 estrelas.");
      }
   }

   @DeleteMapping({"/mine"})
   public Map deleteMine(@PathVariable String productId, HttpServletRequest req) {
      this.reviews.deleteMine(this.userId(req), productId);
      return Map.of("ok", true);
   }

   private Long userId(HttpServletRequest req) {
      return (Long)req.getAttribute("coreplugins.userId");
   }

   public static record ReviewReq(Integer rating, String comment) {
   }
}
