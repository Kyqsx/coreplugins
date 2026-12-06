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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/** API chamada pelo loader dentro do servidor Minecraft do cliente. */
@RestController
public class PublicController {

    public record AuthRequest(@Min(1) @Max(65535) int port,
                              @NotBlank @Size(min = 8, max = 64) String nonce,
                              @Size(max = 32) String loader,
                              @Size(max = 16) String platform) {
    }

    private final LicenseService licenses;
    private final ProductService productService;
    private final SigningService signing;
    private final LicenseProperties props;
    private final LoaderService loader;

    public PublicController(LicenseService licenses, ProductService productService, SigningService signing,
                            LicenseProperties props, LoaderService loader) {
        this.licenses = licenses;
        this.productService = productService;
        this.signing = signing;
        this.props = props;
        this.loader = loader;
    }

    /**
     * O IP vem da conexão (não do corpo): é ele que vale como licença. Todas as respostas, inclusive
     * negações, são assinadas. O HTTP status acompanha o status só por conveniência de depuração.
     */
    @PostMapping("/api/v1/auth")
    public ResponseEntity<LicenseService.AuthResponse> auth(@Valid @RequestBody AuthRequest body,
                                                            HttpServletRequest request) {
        String ip = ClientIp.resolve(request, props.trustForwardedFor());
        LicenseService.AuthResponse response = licenses.authenticate(ip, body.port(), body.nonce(), body.platform());
        int http = switch (response.status()) {
            case "ok" -> 200;
            case "revoked" -> 403;
            default -> 404;
        };
        return ResponseEntity.status(http).contentType(MediaType.APPLICATION_JSON).body(response);
    }

    @GetMapping("/api/v1/products/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable String id,
                                             @RequestParam @Min(1) @Max(65535) int port,
                                             @RequestParam(required = false) String version,
                                             HttpServletRequest request) throws Exception {
        String ip = ClientIp.resolve(request, props.trustForwardedFor());
        // 404 também para "sem licença": não revela quais produtos existem
        Optional<ProductVersion> pv = licenses.authorizeDownload(ip, port, id, version);
        if (pv.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Optional<byte[]> jar = productService.jarBytes(pv.get().getId());
        if (jar.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(jar.get().length)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(jar.get());
    }

    /** Chave pública para embutir no loader (loader-core/src/main/resources/license-public.key). */
    @GetMapping(value = "/api/v1/public-key", produces = MediaType.TEXT_PLAIN_VALUE)
    public String publicKey() {
        return signing.publicKeyBase64();
    }

    /** As duas chaves públicas (atual e próxima), uma por linha, prontas para loader-core/src/main/resources/license-public.key. */
    @GetMapping(value = "/api/v1/public-keys", produces = MediaType.TEXT_PLAIN_VALUE)
    public String publicKeys() {
        return String.join("\n", signing.publicKeysBase64()) + "\n";
    }

    public record LoaderChecksum(boolean available, String sha256, long sizeBytes, String updatedAt, String signature) {
    }

    /**
     * SHA-256 do corePlugins.jar atual, publicado sem exigir login (achado A-02: antes só dava pra conferir o hash
     * de dentro da Área do Cliente, ou seja, confiando no mesmo canal que se quer auditar). A resposta é assinada
     * com a MESMA chave RSA que o loader já embute (ver /api/v1/public-keys): quem tem o loader consegue verificar
     * a assinatura offline, sem precisar confiar de novo no servidor na hora da checagem — e um atacante que só
     * comprometa a aplicação web (não o banco com a chave privada cifrada por MASTER_KEY) não consegue forjar um
     * hash diferente aqui sem a assinatura quebrar.
     *
     * <p>Verificação fora do servidor: baixe {@code /api/v1/products/{id}/download} (ou o corePlugins.jar da Área
     * do Cliente), rode {@code sha256sum} e compare com o campo {@code sha256} aqui. Para o loader em si, veja
     * também "Verificando a integridade do corePlugins.jar" no README.
     */
    @GetMapping("/api/v1/loader/checksum")
    public LoaderChecksum loaderChecksum() {
        LoaderService.Info info = loader.info();
        if (!info.available() || info.sha256() == null) {
            // "disk" (dev local) não guarda sha256 calculado; só o jar gravado no banco (fluxo de produção) tem.
            return new LoaderChecksum(false, null, info.sizeBytes(), null, null);
        }
        String updatedAt = info.updatedAt() == null ? "" : info.updatedAt().toString();
        String canonical = "loader-checksum:v1:" + info.sha256() + ":" + info.sizeBytes() + ":" + updatedAt;
        return new LoaderChecksum(true, info.sha256(), info.sizeBytes(), updatedAt, signing.sign(canonical));
    }
}
