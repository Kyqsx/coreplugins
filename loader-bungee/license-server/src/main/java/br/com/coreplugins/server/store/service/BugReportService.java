package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.store.model.BugAttachment;
import br.com.coreplugins.server.store.model.BugReport;
import br.com.coreplugins.server.store.repo.BugAttachmentRepository;
import br.com.coreplugins.server.store.repo.BugReportRepository;
import br.com.coreplugins.server.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/** Reports de bug: o cliente envia (com anexos) e acompanha; o admin muda o status e responde. */
@Service
public class BugReportService {

    public static final int MAX_FILES = 5;
    public static final int MAX_FILE_BYTES = 5 * 1024 * 1024;
    public static final int MAX_TOTAL_BYTES = 15 * 1024 * 1024;
    private static final int MAX_PER_HOUR = 5;
    private static final Set<String> PLATFORMS = Set.of("bukkit", "bungee", "velocity", "site");
    private static final Set<String> STATUSES = Set.of(BugReport.OPEN, BugReport.IN_REVIEW, BugReport.RESOLVED, BugReport.REJECTED);

    public record AttachmentView(Long id, String fileName, String contentType, int sizeBytes) {
    }

    /** O que o cliente vê dos próprios reports. */
    public record BugView(Long id, String title, String description, String productId, String productName,
                          String platform, String status, String adminNote, Instant createdAt, Instant updatedAt,
                          List<AttachmentView> attachments) {
    }

    /** O que o admin vê: o mesmo, mais quem enviou. */
    public record AdminBugView(Long id, Long customerId, String customerName, String customerEmail, String title,
                               String description, String productId, String productName, String platform,
                               String status, String adminNote, Instant createdAt, Instant updatedAt,
                               List<AttachmentView> attachments) {
    }

    public record Download(String fileName, String contentType, byte[] data) {
    }

    private final BugReportRepository bugs;
    private final BugAttachmentRepository attachments;
    private final ProductRepository products;
    private final CustomerRepository customers;

    public BugReportService(BugReportRepository bugs, BugAttachmentRepository attachments, ProductRepository products,
                            CustomerRepository customers) {
        this.bugs = bugs;
        this.attachments = attachments;
        this.products = products;
        this.customers = customers;
    }

    // ------------------------------------------------------------------ cliente

    @Transactional(rollbackFor = Exception.class)
    public BugView create(Customer customer, String title, String description, String productId, String platform,
                          List<MultipartFile> files) throws IOException {
        String t = text(title, false).trim();
        String d = text(description, true).trim();
        if (t.length() < 5 || t.length() > 120) {
            throw new IllegalArgumentException("O título precisa ter de 5 a 120 caracteres.");
        }
        if (d.length() < 10 || d.length() > 4000) {
            throw new IllegalArgumentException("A descrição precisa ter de 10 a 4000 caracteres.");
        }
        String pid = blankToNull(productId);
        if (pid != null && !products.existsById(pid)) {
            throw new IllegalArgumentException("Plugin não encontrado.");
        }
        String plat = blankToNull(platform);
        if (plat != null && !PLATFORMS.contains(plat)) {
            throw new IllegalArgumentException("Plataforma inválida.");
        }
        if (bugs.countByCustomerIdAndCreatedAtAfter(customer.getId(), Instant.now().minus(1, ChronoUnit.HOURS)) >= MAX_PER_HOUR) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Você enviou muitos reports em pouco tempo. Tente de novo daqui a pouco.");
        }

        // Valida todos os anexos antes de gravar qualquer coisa.
        List<MultipartFile> real = files == null ? List.of()
                : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (real.size() > MAX_FILES) {
            throw new IllegalArgumentException("Envie no máximo " + MAX_FILES + " anexos.");
        }
        List<Object[]> checked = new ArrayList<>(); // {nome, tipo, bytes}
        long total = 0;
        for (MultipartFile f : real) {
            if (f.getSize() > MAX_FILE_BYTES) {
                throw new IllegalArgumentException("O arquivo \"" + safeName(f.getOriginalFilename()) + "\" passa de "
                        + (MAX_FILE_BYTES / 1048576) + " MB.");
            }
            byte[] bytes = f.getBytes();
            total += bytes.length;
            if (total > MAX_TOTAL_BYTES) {
                throw new IllegalArgumentException("Os anexos passam de " + (MAX_TOTAL_BYTES / 1048576) + " MB no total.");
            }
            String name = safeName(f.getOriginalFilename());
            String type = detectType(bytes, name);
            if (type == null) {
                throw new IllegalArgumentException("Formato não aceito em \"" + name + "\". Envie PNG, JPG, WebP, GIF, .log ou .txt.");
            }
            checked.add(new Object[]{withExtension(name, type), type, bytes});
        }

        BugReport saved = bugs.save(new BugReport(customer.getId(), t, d, pid, plat));
        for (Object[] c : checked) {
            attachments.save(new BugAttachment(saved.getId(), (String) c[0], (String) c[1], (byte[]) c[2]));
        }
        return clientViews(List.of(saved)).get(0);
    }

    @Transactional(readOnly = true)
    public List<BugView> mine(Long customerId) {
        return clientViews(bugs.findTop100ByCustomerIdOrderByCreatedAtDesc(customerId));
    }

    @Transactional(readOnly = true)
    public Download mineAttachment(Long customerId, Long reportId, Long attachmentId) {
        if (!bugs.existsByIdAndCustomerId(reportId, customerId)) {
            throw ApiException.notFound("Anexo não encontrado.");
        }
        return content(reportId, attachmentId);
    }

    // ------------------------------------------------------------------ admin

    @Transactional(readOnly = true)
    public List<AdminBugView> adminList(String status) {
        String s = blankToNull(status);
        if (s != null && !STATUSES.contains(s)) {
            throw new IllegalArgumentException("Status inválido.");
        }
        List<BugReport> rows = s == null ? bugs.findTop200ByOrderByCreatedAtDesc() : bugs.findTop200ByStatusOrderByCreatedAtDesc(s);
        return adminViews(rows);
    }

    @Transactional(rollbackFor = Exception.class)
    public AdminBugView adminUpdate(Long id, String status, String note) {
        BugReport r = bugs.findById(id).orElseThrow(() -> ApiException.notFound("Report não encontrado."));
        if (status != null && !status.isBlank()) {
            if (!STATUSES.contains(status)) {
                throw new IllegalArgumentException("Status inválido.");
            }
            r.setStatus(status);
        }
        if (note != null) {
            String n = text(note, true).trim();
            if (n.length() > 2000) {
                throw new IllegalArgumentException("A resposta passa de 2000 caracteres.");
            }
            r.setAdminNote(n.isEmpty() ? null : n);
        }
        r.touch();
        return adminViews(List.of(bugs.save(r))).get(0);
    }

    @Transactional(rollbackFor = Exception.class)
    public void adminDelete(Long id) {
        if (!bugs.existsById(id)) {
            throw ApiException.notFound("Report não encontrado.");
        }
        attachments.deleteByReportId(id);
        bugs.deleteById(id);
    }

    @Transactional(readOnly = true)
    public Download adminAttachment(Long reportId, Long attachmentId) {
        return content(reportId, attachmentId);
    }

    // ------------------------------------------------------------------ montagem das respostas

    private Download content(Long reportId, Long attachmentId) {
        List<Object[]> rows = attachments.findContent(reportId, attachmentId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("Anexo não encontrado.");
        }
        Object[] r = rows.get(0);
        return new Download((String) r[0], (String) r[1], (byte[]) r[2]);
    }

    private Map<Long, List<AttachmentView>> attachmentsOf(List<BugReport> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<AttachmentView>> out = new HashMap<>();
        for (Object[] r : attachments.findMeta(rows.stream().map(BugReport::getId).toList())) {
            out.computeIfAbsent((Long) r[0], k -> new ArrayList<>())
                    .add(new AttachmentView((Long) r[1], (String) r[2], (String) r[3], ((Number) r[4]).intValue()));
        }
        return out;
    }

    private Map<String, String> productNames(List<BugReport> rows) {
        Set<String> ids = rows.stream().map(BugReport::getProductId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return products.findAllById(ids).stream().collect(Collectors.toMap(Product::getId, Product::getName));
    }

    private List<BugView> clientViews(List<BugReport> rows) {
        Map<Long, List<AttachmentView>> att = attachmentsOf(rows);
        Map<String, String> names = productNames(rows);
        return rows.stream().map(r -> new BugView(r.getId(), r.getTitle(), r.getDescription(), r.getProductId(),
                r.getProductId() == null ? null : names.get(r.getProductId()), r.getPlatform(), r.getStatus(),
                r.getAdminNote(), r.getCreatedAt(), r.getUpdatedAt(), att.getOrDefault(r.getId(), List.of()))).toList();
    }

    private List<AdminBugView> adminViews(List<BugReport> rows) {
        Map<Long, List<AttachmentView>> att = attachmentsOf(rows);
        Map<String, String> names = productNames(rows);
        Map<Long, Customer> owners = customers.findAllById(rows.stream().map(BugReport::getCustomerId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Customer::getId, c -> c));
        return rows.stream().map(r -> {
            Customer c = owners.get(r.getCustomerId());
            return new AdminBugView(r.getId(), r.getCustomerId(), c == null ? "(conta apagada)" : c.getName(),
                    c == null ? "" : c.getEmail(), r.getTitle(), r.getDescription(), r.getProductId(),
                    r.getProductId() == null ? null : names.get(r.getProductId()), r.getPlatform(), r.getStatus(),
                    r.getAdminNote(), r.getCreatedAt(), r.getUpdatedAt(), att.getOrDefault(r.getId(), List.of()));
        }).toList();
    }

    // ------------------------------------------------------------------ validação

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Remove caracteres de controle (menos quebra de linha e tab, se permitido). */
    private static String text(String s, boolean multiline) {
        if (s == null) {
            return "";
        }
        String clean = s.replace("\r\n", "\n").replace('\r', '\n');
        if (!multiline) {
            clean = clean.replace('\n', ' ');
        }
        return clean.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "");
    }

    static String safeName(String original) {
        String n = original == null ? "" : original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (n.isEmpty()) {
            n = "arquivo";
        }
        return n.length() > 80 ? n.substring(n.length() - 80) : n;
    }

    private static String withExtension(String name, String type) {
        String ext = switch (type) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> null;
        };
        if (ext == null) {
            return name;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        boolean ok = lower.endsWith(ext) || (ext.equals(".jpg") && lower.endsWith(".jpeg"));
        return ok ? name : name + ext;
    }

    /** O tipo vem do conteúdo (assinatura dos bytes), nunca do que o navegador disse. */
    static String detectType(byte[] b, String name) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') {
            return "image/gif";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if ((lower.endsWith(".log") || lower.endsWith(".txt")) && looksLikeText(b)) {
            return "text/plain";
        }
        return null;
    }

    /** Texto de verdade: sem bytes nulos (binário). ESC fica liberado porque logs de console trazem cores ANSI. */
    private static boolean looksLikeText(byte[] b) {
        int n = Math.min(b.length, 16384);
        for (int i = 0; i < n; i++) {
            if (b[i] == 0) {
                return false;
            }
        }
        return true;
    }
}
