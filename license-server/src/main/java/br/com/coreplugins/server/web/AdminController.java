package br.com.coreplugins.server.web;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.model.ProductVersion;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.repo.ProductVersionRepository;
import br.com.coreplugins.server.service.AdminService;
import br.com.coreplugins.server.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/api/admin"})
public class AdminController {
   private final AdminService admin;
   private final ProductService productService;
   private final CustomerRepository customers;
   private final ProductRepository products;
   private final ProductVersionRepository versions;

   public AdminController(AdminService admin, ProductService productService, CustomerRepository customers, ProductRepository products, ProductVersionRepository versions) {
      this.admin = admin;
      this.productService = productService;
      this.customers = customers;
      this.products = products;
      this.versions = versions;
   }

   @PostMapping({"/customers"})
   public Customer createCustomer(@RequestBody @Valid CustomerReq r) {
      return this.admin.createCustomer(r.name(), r.email());
   }

   @GetMapping({"/customers"})
   public List customers() {
      return this.customers.findAll();
   }

   @PostMapping({"/servers"})
   public AdminService.ServerView createServer(@RequestBody @Valid ServerReq r) {
      return this.admin.createServer(r.customerId(), r.ip(), r.port(), r.label(), r.products());
   }

   @GetMapping({"/servers"})
   public List servers(@RequestParam(required = false) Long customerId) {
      return this.admin.listServers(customerId);
   }

   @PutMapping({"/servers/{id}/address"})
   public AdminService.ServerView changeAddress(@PathVariable Long id, @RequestBody @Valid AddressReq r) {
      return this.admin.updateAddress(id, r.ip(), r.port(), r.label());
   }

   @PutMapping({"/servers/{id}/products"})
   public AdminService.ServerView setProducts(@PathVariable Long id, @RequestBody ProductsReq r) {
      return this.admin.setProducts(id, r.products());
   }

   @DeleteMapping({"/servers/{id}"})
   public void deleteServer(@PathVariable Long id) {
      this.admin.deleteServer(id);
   }

   @PostMapping({"/servers/{id}/revoke"})
   public AdminService.ServerView revoke(@PathVariable Long id) {
      return this.admin.setActive(id, false);
   }

   @PostMapping({"/servers/{id}/activate"})
   public AdminService.ServerView activate(@PathVariable Long id) {
      return this.admin.setActive(id, true);
   }

   @PostMapping({"/products"})
   public Product createProduct(@RequestBody @Valid ProductReq r) {
      return this.productService.create(r.id(), r.name(), r.description(), r.priceCents(), r.category(), r.command());
   }

   @GetMapping({"/products"})
   public List products() {
      return this.products.findAll();
   }

   @GetMapping({"/products/{id}/versions"})
   public List versions(@PathVariable String id) {
      return this.versions.findByProductIdOrderByCreatedAtDesc(id);
   }

   @PostMapping(
      value = {"/products/{id}/versions"},
      consumes = {"multipart/form-data"}
   )
   public ProductVersion upload(@PathVariable String id, @RequestParam String version, @RequestParam(defaultValue = "true") boolean latest, @RequestParam(required = false) String changelog, @RequestParam("file") MultipartFile file) throws IOException {
      return this.productService.addVersion(id, version, file, latest, changelog);
   }

   @PutMapping({"/products/{id}/versions/{version}/changelog"})
   public ProductVersion setChangelog(@PathVariable String id, @PathVariable String version, @RequestBody ChangelogReq r) {
      return this.productService.setChangelog(id, version, r.changelog());
   }

   @PostMapping(
      value = {"/products/{id}/versions/{version}"},
      consumes = {"multipart/form-data"}
   )
   public ProductVersion editVersion(@PathVariable String id, @PathVariable String version, @RequestParam(required = false) String newVersion, @RequestParam(value = "file",required = false) MultipartFile file) throws IOException {
      return this.productService.updateVersion(id, version, newVersion, file);
   }

   @GetMapping({"/products/{id}/images"})
   public List images(@PathVariable String id) {
      return this.productService.listImages(id);
   }

   @PostMapping(
      value = {"/products/{id}/images"},
      consumes = {"multipart/form-data"}
   )
   public ProductService.ImageMeta uploadImage(@PathVariable String id, @RequestParam("file") MultipartFile file) throws IOException {
      return this.productService.addImage(id, file);
   }

   @PutMapping({"/products/{id}/images/order"})
   public Map reorderImages(@PathVariable String id, @RequestBody ImageOrderReq r) {
      this.productService.reorderImages(id, r.ids());
      return Map.of("ok", true);
   }

   @DeleteMapping({"/products/{id}/images/{imageId}"})
   public Map deleteImage(@PathVariable String id, @PathVariable Long imageId) {
      this.productService.deleteImage(id, imageId);
      return Map.of("ok", true);
   }

   @DeleteMapping({"/products/{id}/versions/{version}"})
   public Map deleteVersion(@PathVariable String id, @PathVariable String version) throws IOException {
      this.productService.deleteVersion(id, version);
      return Map.of("ok", true);
   }

   @DeleteMapping({"/products/{id}"})
   public Map deleteProduct(@PathVariable String id) throws IOException {
      this.productService.deleteProduct(id);
      return Map.of("ok", true);
   }

   public static record CustomerReq(@NotBlank String name, @NotBlank @Email String email) {
   }

   public static record ProductReq(@NotBlank String id, @NotBlank String name, String description, @Min(0L) Integer priceCents, String category, String command) {
   }

   public static record ServerReq(@NotNull Long customerId, @NotBlank String ip, @Min(1L) @Max(65535L) int port, String label, List products) {
   }

   public static record AddressReq(@NotBlank String ip, @Min(1L) @Max(65535L) int port, String label) {
   }

   public static record ProductsReq(List products) {
   }

   public static record ImageOrderReq(List ids) {
   }

   public static record ChangelogReq(String changelog) {
   }
}
