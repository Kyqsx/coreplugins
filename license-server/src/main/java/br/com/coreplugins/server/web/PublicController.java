package br.com.coreplugins.server.web;

import br.com.coreplugins.server.config.LicenseProperties;
import br.com.coreplugins.server.crypto.SigningService;
import br.com.coreplugins.server.model.ProductVersion;
import br.com.coreplugins.server.service.ClientIp;
import br.com.coreplugins.server.service.LicenseService;
import br.com.coreplugins.server.service.LoaderService;
import br.com.coreplugins.server.service.ProductService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PublicController {
   private static final Logger log = LoggerFactory.getLogger(PublicController.class);
   private final LicenseService licenses;
   private final ProductService productService;
   private final SigningService signing;
   private final LicenseProperties props;
   private final LoaderService loader;

   public PublicController(LicenseService licenses, ProductService productService, SigningService signing, LicenseProperties props, LoaderService loader) {
      this.licenses = licenses;
      this.productService = productService;
      this.signing = signing;
      this.props = props;
      this.loader = loader;
   }

   @PostMapping({"/api/v1/auth"})
   public ResponseEntity auth(@RequestBody @Valid AuthRequest body, HttpServletRequest request) {
      String ip = ClientIp.resolve(request, this.props.trustForwardedFor());
      log.info("auth platform={} porta={} ip={} (remote={}, xff={}, trustXff={})", new Object[]{body.platform(), body.port(), ip, request.getRemoteAddr(), request.getHeader("X-Forwarded-For"), this.props.trustForwardedFor()});
      LicenseService.AuthResponse response = this.licenses.authenticate(ip, body.port(), body.nonce(), body.platform());
      short var10000;
      switch (response.status()) {
         case "ok" -> var10000 = 200;
         case "revoked" -> var10000 = 403;
         default -> var10000 = 404;
      }

      int http = var10000;
      return ResponseEntity.status(http).contentType(MediaType.APPLICATION_JSON).body(response);
   }

   @GetMapping({"/api/v1/products/{id}/download"})
   public ResponseEntity download(@PathVariable String id, @RequestParam @Min(1L) @Max(65535L) int port, @RequestParam(required = false) String version, HttpServletRequest request) throws Exception {
      String ip = ClientIp.resolve(request, this.props.trustForwardedFor());
      Optional<ProductVersion> pv = this.licenses.authorizeDownload(ip, port, id, version);
      if (pv.isEmpty()) {
         return ResponseEntity.notFound().build();
      } else {
         Optional<byte[]> jar = this.productService.jarBytes(((ProductVersion)pv.get()).getId());
         return jar.isEmpty() ? ResponseEntity.notFound().build() : ((ResponseEntity.BodyBuilder)ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).contentLength((long)((byte[])jar.get()).length).header("Cache-Control", new String[]{"no-store"})).body((byte[])jar.get());
      }
   }

   @GetMapping(
      value = {"/api/v1/public-key"},
      produces = {"text/plain"}
   )
   public String publicKey() {
      return this.signing.publicKeyBase64();
   }

   @GetMapping(
      value = {"/api/v1/public-keys"},
      produces = {"text/plain"}
   )
   public String publicKeys() {
      return String.join("\n", this.signing.publicKeysBase64()) + "\n";
   }

   @GetMapping({"/api/v1/loader/checksum"})
   public LoaderChecksum loaderChecksum() {
      LoaderService.Info info = this.loader.info();
      if (info.available() && info.sha256() != null) {
         String updatedAt = info.updatedAt() == null ? "" : info.updatedAt().toString();
         String var10000 = info.sha256();
         String canonical = "loader-checksum:v1:" + var10000 + ":" + info.sizeBytes() + ":" + updatedAt;
         return new LoaderChecksum(true, info.sha256(), info.sizeBytes(), updatedAt, this.signing.sign(canonical));
      } else {
         return new LoaderChecksum(false, (String)null, info.sizeBytes(), (String)null, (String)null);
      }
   }

   public static record AuthRequest(@Min(1L) @Max(65535L) int port, @NotBlank @Size(
   min = 8,
   max = 64
) String nonce, @Size(
   max = 32
) String loader, @Size(
   max = 16
) String platform) {
   }

   public static record LoaderChecksum(boolean available, String sha256, long sizeBytes, String updatedAt, String signature) {
   }
}
