package br.com.coreplugins.server.web;

import br.com.coreplugins.server.service.LoaderService;
import java.io.IOException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/api/admin"})
public class AdminLoaderController {
   private final LoaderService loader;

   public AdminLoaderController(LoaderService loader) {
      this.loader = loader;
   }

   @GetMapping({"/loader"})
   public LoaderService.Info info() {
      return this.loader.info();
   }

   @PostMapping(
      value = {"/loader"},
      consumes = {"multipart/form-data"}
   )
   public LoaderService.Info upload(@RequestParam("file") MultipartFile file) throws IOException {
      return this.loader.upload(file);
   }
}
