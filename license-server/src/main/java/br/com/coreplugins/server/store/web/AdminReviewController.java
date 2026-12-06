package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.ReviewService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/admin/reviews"})
public class AdminReviewController {
   private final ReviewService reviews;

   public AdminReviewController(ReviewService reviews) {
      this.reviews = reviews;
   }

   @GetMapping
   public List list(@RequestParam(value = "productId",required = false) String productId, @RequestParam(value = "visibility",required = false) String visibility) {
      return this.reviews.adminList(productId, visibility);
   }

   @PutMapping({"/{id}"})
   public ReviewService.AdminReviewView update(@PathVariable Long id, @RequestBody UpdateReq r) {
      return this.reviews.adminUpdate(id, r.hidden(), r.reply());
   }

   @DeleteMapping({"/{id}"})
   public Map delete(@PathVariable Long id) {
      this.reviews.adminDelete(id);
      return Map.of("ok", true);
   }

   public static record UpdateReq(Boolean hidden, String reply) {
   }
}
