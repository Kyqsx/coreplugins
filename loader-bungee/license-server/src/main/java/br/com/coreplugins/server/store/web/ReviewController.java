package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.store.security.UserAuthFilter;
import br.com.coreplugins.server.store.service.ReviewService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Avaliações dos plugins. A lista é pública (aparece na página do plugin sem login); avaliar, editar e apagar a
 * própria avaliação exige login (e ter comprado o plugin, conferido no serviço).
 */
@RestController
@RequestMapping("/api/store/products/{productId}/reviews")
public class ReviewController {

    public record ReviewReq(Integer rating, String comment) {
    }

    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    /** Pública (veja UserAuthFilter.isPublic). */
    @GetMapping
    public ReviewService.ReviewsView list(@PathVariable String productId) {
        return reviews.list(productId);
    }

    @GetMapping("/mine")
    public ReviewService.MyReviewView mine(@PathVariable String productId, HttpServletRequest req) {
        return reviews.mine(userId(req), productId);
    }

    @PutMapping("/mine")
    public ReviewService.MineView save(@PathVariable String productId, @RequestBody ReviewReq body, HttpServletRequest req) {
        if (body == null || body.rating() == null) {
            throw new IllegalArgumentException("Escolha de 1 a 5 estrelas.");
        }
        return reviews.save(userId(req), productId, body.rating(), body.comment());
    }

    @DeleteMapping("/mine")
    public Map<String, Object> deleteMine(@PathVariable String productId, HttpServletRequest req) {
        reviews.deleteMine(userId(req), productId);
        return Map.of("ok", true);
    }

    private Long userId(HttpServletRequest req) {
        return (Long) req.getAttribute(UserAuthFilter.USER_ATTR);
    }
}
