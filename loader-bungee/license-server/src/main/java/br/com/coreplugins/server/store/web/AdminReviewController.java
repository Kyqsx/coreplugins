package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.service.ReviewService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Avaliações no painel admin (protegido pela sessão de administrador, como todo /api/admin/**). */
@RestController
@RequestMapping("/api/admin/reviews")
public class AdminReviewController {

    /** Os dois campos são opcionais: manda só o que mudou. {@code reply} vazio apaga a resposta. */
    public record UpdateReq(Boolean hidden, String reply) {
    }

    private final ReviewService reviews;

    public AdminReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    public List<ReviewService.AdminReviewView> list(@RequestParam(value = "productId", required = false) String productId,
                                                    @RequestParam(value = "visibility", required = false) String visibility) {
        return reviews.adminList(productId, visibility);
    }

    @PutMapping("/{id}")
    public ReviewService.AdminReviewView update(@PathVariable Long id, @RequestBody UpdateReq r) {
        return reviews.adminUpdate(id, r.hidden(), r.reply());
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        reviews.adminDelete(id);
        return Map.of("ok", true);
    }
}
