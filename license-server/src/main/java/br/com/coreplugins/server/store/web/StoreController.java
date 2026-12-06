package br.com.coreplugins.server.store.web;

import br.com.coreplugins.server.config.LicenseProperties;
import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.model.ProductVersion;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.repo.ProductVersionRepository;
import br.com.coreplugins.server.service.AdminService;
import br.com.coreplugins.server.service.ClientIp;
import br.com.coreplugins.server.service.LoaderService;
import br.com.coreplugins.server.service.ProductService;
import br.com.coreplugins.server.store.model.Entitlement;
import br.com.coreplugins.server.store.repo.EntitlementRepository;
import br.com.coreplugins.server.store.security.CaptchaService;
import br.com.coreplugins.server.store.service.AuthService;
import br.com.coreplugins.server.store.service.CheckinService;
import br.com.coreplugins.server.store.service.OrderService;
import br.com.coreplugins.server.store.service.StoreServerService;
import br.com.coreplugins.server.store.service.WalletService;
import br.com.coreplugins.server.web.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/store"})
public class StoreController {
   private final AuthService auth;
   private final OrderService orders;
   private final StoreServerService servers;
   private final ProductRepository products;
   private final EntitlementRepository entitlements;
   private final ProductVersionRepository versions;
   private final LicenseProperties props;
   private final WalletService wallet;
   private final ProductService productService;
   private final CheckinService checkin;
   private final LoaderService loader;
   private final CaptchaService captcha;

   public StoreController(AuthService auth, OrderService orders, StoreServerService servers, ProductRepository products, EntitlementRepository entitlements, ProductVersionRepository versions, LicenseProperties props, WalletService wallet, ProductService productService, CheckinService checkin, LoaderService loader, CaptchaService captcha) {
      this.auth = auth;
      this.orders = orders;
      this.servers = servers;
      this.products = products;
      this.entitlements = entitlements;
      this.versions = versions;
      this.props = props;
      this.wallet = wallet;
      this.productService = productService;
      this.checkin = checkin;
      this.loader = loader;
      this.captcha = captcha;
   }

   @GetMapping({"/catalog"})
   public List catalog() {
      List<CatalogItem> out = new ArrayList();
      Map<String, List<Long>> media = this.productService.imageIdsByProduct();

      for(Product p : this.products.findAll()) {
         if (p.isActive() && p.getPriceCents() > 0 && p.getLatestVersion() != null) {
            out.add(item(p, (List)media.getOrDefault(p.getId(), List.of())));
         }
      }

      out.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
      return out;
   }

   @GetMapping({"/products/{id}/images/{imageId}"})
   public ResponseEntity image(@PathVariable String id, @PathVariable Long imageId) {
      return (ResponseEntity)this.productService.imageContent(id, imageId).map((img) -> ((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)ResponseEntity.ok().contentType(MediaType.parseMediaType(img.contentType())).contentLength((long)img.data().length).cacheControl(CacheControl.maxAge(365L, TimeUnit.DAYS).cachePublic().immutable())).header("X-Content-Type-Options", new String[]{"nosniff"})).header("Content-Security-Policy", new String[]{"default-src 'none'; sandbox"})).body(img.data())).orElseGet(() -> ResponseEntity.notFound().build());
   }

   @PostMapping({"/auth/register"})
   public AuthService.Registered register(@RequestBody RegisterReq r, HttpServletRequest req) {
      return this.auth.register(r.name(), r.email(), r.password(), ClientIp.safe(req, this.props.trustForwardedFor()));
   }

   @PostMapping({"/auth/resend-verification"})
   public Map resendVerification(@RequestBody EmailReq r, HttpServletRequest req) {
      this.auth.resendVerification(r.email(), ClientIp.safe(req, this.props.trustForwardedFor()));
      return Map.of("ok", true, "message", "Se esse e-mail tiver uma conta pendente, enviamos um novo link de confirmação.");
   }

   @PostMapping({"/auth/verify-email"})
   public Map verifyEmail(@RequestBody TokenReq r, HttpServletRequest req) {
      this.auth.verifyEmail(r.token(), ClientIp.safe(req, this.props.trustForwardedFor()));
      return Map.of("ok", true);
   }

   @PostMapping({"/auth/login"})
   public AuthService.Session login(@RequestBody LoginReq r, HttpServletRequest req) {
      return this.auth.login(r.email(), r.password(), r.captchaToken(), ClientIp.safe(req, this.props.trustForwardedFor()));
   }

   @PostMapping({"/auth/forgot-password"})
   public Map forgotPassword(@RequestBody ForgotPasswordReq r, HttpServletRequest req) {
      this.auth.forgotPassword(r.email(), ClientIp.safe(req, this.props.trustForwardedFor()));
      return Map.of("ok", true, "message", "Se esse e-mail tiver uma conta, enviamos um link para redefinir a senha.");
   }

   @PostMapping({"/auth/reset-password"})
   public AuthService.Session resetPassword(@RequestBody ResetPasswordReq r, HttpServletRequest req) {
      return this.auth.resetPassword(r.token(), r.newPassword(), ClientIp.safe(req, this.props.trustForwardedFor()));
   }

   @GetMapping({"/auth/captcha"})
   public Map captchaConfig() {
      return this.captcha.enabled() ? Map.of("enabled", true, "siteKey", this.captcha.siteKey()) : Map.of("enabled", false);
   }

   @PostMapping({"/mercadopago/webhook"})
   public Map webhook(@RequestBody(required = false) JsonNode body, @RequestParam(value = "data.id",required = false) String queryId) {
      String id = queryId;
      if (queryId == null && body != null) {
         id = body.path("data").path("id").asText((String)null);
      }

      this.orders.onPaymentNotification(id);
      return Map.of("ok", true);
   }

   @PostMapping({"/logout"})
   public Map logout(HttpServletRequest req) {
      this.auth.logout((Long)req.getAttribute("coreplugins.userId"));
      return Map.of("ok", true);
   }

   @PutMapping({"/password"})
   public AuthService.Session changePassword(@RequestBody PasswordReq r, HttpServletRequest req) {
      return this.auth.changePassword((Long)req.getAttribute("coreplugins.userId"), r.currentPassword(), r.newPassword(), ClientIp.safe(req, this.props.trustForwardedFor()));
   }

   @GetMapping({"/me"})
   public Me me(HttpServletRequest req) {
      Customer c = this.customer(req);
      this.orders.releaseExpired(c.getId());
      return new Me(c.getId(), c.getName(), c.getEmail(), this.wallet.balance(c.getId()));
   }

   @PostMapping({"/orders"})
   public OrderService.OrderView checkout(@RequestBody CheckoutReq r, HttpServletRequest req) {
      return this.orders.checkout(this.customer(req), r.productIds(), r.couponCode(), Boolean.TRUE.equals(r.useBalance()));
   }

   @PostMapping({"/quote"})
   public OrderService.Quote quote(@RequestBody QuoteReq r, HttpServletRequest req) {
      return this.orders.quote(this.customer(req), r.productIds(), r.couponCode());
   }

   @GetMapping({"/wallet"})
   public WalletService.WalletView wallet(HttpServletRequest req) {
      this.orders.releaseExpired(this.customer(req).getId());
      return this.wallet.view(this.customer(req).getId());
   }

   @PostMapping({"/deposits/quote"})
   public OrderService.DepositQuote quoteDeposit(@RequestBody DepositReq r, HttpServletRequest req) {
      return this.orders.quoteDeposit(this.customer(req), r.amountCents() == null ? 0 : r.amountCents(), r.couponCode());
   }

   @PostMapping({"/deposits"})
   public OrderService.OrderView deposit(@RequestBody DepositReq r, HttpServletRequest req) {
      return this.orders.createDeposit(this.customer(req), r.amountCents() == null ? 0 : r.amountCents(), r.couponCode());
   }

   @GetMapping({"/orders"})
   public List orders(HttpServletRequest req) {
      return this.orders.list(this.customer(req).getId());
   }

   @GetMapping({"/orders/{id}"})
   public OrderService.OrderView order(@PathVariable Long id, HttpServletRequest req) {
      return this.orders.get(this.customer(req).getId(), id);
   }

   @GetMapping({"/library"})
   public List library(HttpServletRequest req) {
      List<LibraryItem> out = new ArrayList();
      Map<String, List<Long>> media = this.productService.imageIdsByProduct();

      for(Entitlement e : this.entitlements.findByCustomerId(this.customer(req).getId())) {
         this.products.findById(e.getProductId()).ifPresent((p) -> {
            List<VersionView> vs = new ArrayList();

            for(ProductVersion v : this.versions.findByProductIdOrderByCreatedAtDesc(p.getId())) {
               vs.add(new VersionView(v.getVersion(), v.getCreatedAt()));
            }

            out.add(new LibraryItem(p.getId(), p.getName(), p.getDescription(), p.getCategory(), p.getCommand(), p.getPriceCents(), p.getLatestVersion(), (List)media.getOrDefault(p.getId(), List.of()), vs));
         });
      }

      return out;
   }

   @GetMapping({"/updates"})
   public List updates(HttpServletRequest req) {
      List<UpdateView> out = new ArrayList();
      Map<String, List<Long>> media = this.productService.imageIdsByProduct();

      for(Entitlement e : this.entitlements.findByCustomerId(this.customer(req).getId())) {
         this.products.findById(e.getProductId()).ifPresent((p) -> {
            List<ProductVersion> vs = this.versions.findByProductIdOrderByCreatedAtDesc(p.getId());
            List<Long> images = (List)media.getOrDefault(p.getId(), List.of());
            Long imageId = images.isEmpty() ? null : (Long)images.get(0);
            Instant released = null;

            for(ProductVersion v : vs) {
               if (v.getVersion().equals(p.getLatestVersion())) {
                  released = v.getCreatedAt();
               }
            }

            for(ProductVersion v : vs) {
               if (released != null && !v.getCreatedAt().isAfter(released)) {
                  out.add(new UpdateView(p.getId(), p.getName(), p.getCategory(), v.getVersion(), v.getChangelog(), v.getCreatedAt(), v.getVersion().equals(p.getLatestVersion()), imageId));
               }
            }

         });
      }

      out.sort((a, b) -> b.createdAt().compareTo(a.createdAt()));
      return (List)(out.size() > 20 ? new ArrayList(out.subList(0, 20)) : out);
   }

   @GetMapping({"/checkin"})
   public CheckinService.View checkinView(HttpServletRequest req) {
      return this.checkin.view(this.customer(req).getId());
   }

   @PostMapping({"/checkin"})
   public CheckinService.Claimed checkinClaim(HttpServletRequest req) {
      Long id = this.customer(req).getId();

      try {
         return this.checkin.claim(id);
      } catch (DataIntegrityViolationException var4) {
         throw ApiException.bad("Você já fez o check-in de hoje. Volte amanhã!");
      }
   }

   @GetMapping({"/loader"})
   public LoaderInfo loaderInfo() {
      LoaderService.Info i = this.loader.info();
      return new LoaderInfo(i.available(), i.sizeBytes(), i.updatedAt());
   }

   @GetMapping({"/loader/download"})
   public ResponseEntity loaderDownload() throws IOException {
      byte[] data = this.loader.bytes().orElseThrow(() -> ApiException.notFound("O corePlugins.jar ainda não está disponível para download."));
      return ((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)ResponseEntity.ok().contentType(MediaType.parseMediaType("application/java-archive")).contentLength((long)data.length).cacheControl(CacheControl.noStore())).header("Content-Disposition", new String[]{"attachment; filename=\"corePlugins.jar\""})).header("X-Content-Type-Options", new String[]{"nosniff"})).body(data);
   }

   @GetMapping({"/servers"})
   public List servers(HttpServletRequest req) {
      return this.servers.list(this.customer(req).getId());
   }

   @PostMapping({"/servers"})
   public AdminService.ServerView createServer(@RequestBody ServerReq r, HttpServletRequest req) {
      return this.servers.create(this.customer(req).getId(), r.ip(), r.port(), r.label());
   }

   @PutMapping({"/servers/{id}/address"})
   public AdminService.ServerView changeAddress(@PathVariable Long id, @RequestBody AddressReq r, HttpServletRequest req) {
      return this.servers.changeAddress(this.customer(req).getId(), id, r.ip(), r.port(), r.label());
   }

   @PutMapping({"/servers/{id}/products"})
   public AdminService.ServerView setProducts(@PathVariable Long id, @RequestBody ProductsReq r, HttpServletRequest req) {
      return this.servers.setProducts(this.customer(req).getId(), id, r.products());
   }

   @DeleteMapping({"/servers/{id}"})
   public void deleteServer(@PathVariable Long id, HttpServletRequest req) {
      this.servers.delete(this.customer(req).getId(), id);
   }

   private Customer customer(HttpServletRequest req) {
      return this.auth.require((Long)req.getAttribute("coreplugins.userId"));
   }

   private static CatalogItem item(Product p, List images) {
      return new CatalogItem(p.getId(), p.getName(), p.getDescription(), p.getCategory(), p.getCommand(), p.getPriceCents(), p.getLatestVersion(), images, p.getYoutubeId(), p.getMcVersions());
   }

   public static record RegisterReq(String name, String email, String password) {
   }

   public static record LoginReq(String email, String password, String captchaToken) {
   }

   public static record PasswordReq(String currentPassword, String newPassword) {
   }

   public static record ForgotPasswordReq(String email) {
   }

   public static record EmailReq(String email) {
   }

   public static record TokenReq(String token) {
   }

   public static record ResetPasswordReq(String token, String newPassword) {
   }

   public static record CheckoutReq(List productIds, String couponCode, Boolean useBalance) {
   }

   public static record QuoteReq(List productIds, String couponCode) {
   }

   public static record DepositReq(Integer amountCents, String couponCode) {
   }

   public static record ServerReq(String ip, Integer port, String label) {
   }

   public static record AddressReq(String ip, Integer port, String label) {
   }

   public static record ProductsReq(List products) {
   }

   public static record CatalogItem(String id, String name, String description, String category, String command, int priceCents, String version, List images, String youtubeId, String mcVersions) {
   }

   public static record VersionView(String version, Instant createdAt) {
   }

   public static record LibraryItem(String id, String name, String description, String category, String command, int priceCents, String version, List images, List versions) {
   }

   public static record Me(Long id, String name, String email, long balanceCents) {
   }

   public static record UpdateView(String productId, String productName, String category, String version, String changelog, Instant createdAt, boolean latest, Long imageId) {
   }

   public static record LoaderInfo(boolean available, long sizeBytes, Instant updatedAt) {
   }
}
