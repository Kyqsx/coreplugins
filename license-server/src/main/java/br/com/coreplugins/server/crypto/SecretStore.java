package br.com.coreplugins.server.crypto;

import br.com.coreplugins.server.config.LicenseProperties;
import br.com.coreplugins.server.repo.ServerSecretRepository;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SecretStore {
   private static final Logger log = LoggerFactory.getLogger(SecretStore.class);
   private final ServerSecretRepository repo;
   private final SecretCipher cipher;

   public SecretStore(ServerSecretRepository repo, LicenseProperties props) {
      this.repo = repo;
      String mk = props.masterKey() == null ? "" : props.masterKey().trim();
      if (mk.isEmpty()) {
         if (props.requireMasterKey()) {
            throw new IllegalStateException("MASTER_KEY é obrigatória neste perfil. Gere uma com: openssl rand -base64 32");
         }

         log.warn("MASTER_KEY não definida: a chave privada e os segredos ficam em TEXTO PURO no banco. Use apenas em desenvolvimento.");
         this.cipher = null;
      } else {
         this.cipher = SecretCipher.fromBase64(mk);
      }

   }

   @Transactional
   public String getOrCreate(String name, String seed, Supplier<String> generator) {
      Optional<String> existing = this.repo.findValue(name);
      if (existing.isPresent()) {
         return this.open(name, existing.get());
      } else {
         String value = seed != null && !seed.isBlank() ? seed.trim() : generator.get();
         this.repo.insertIfAbsent(name, this.seal(name, value));
         String stored = this.repo.findValue(name).orElseThrow(() -> new IllegalStateException("Não foi possível gravar o segredo " + name));
         return this.open(name, stored);
      }
   }

   @Transactional
   public void putAll(Map<String, String> values) {
      for (Map.Entry<String, String> e : values.entrySet()) {
         this.repo.upsert(e.getKey(), this.seal(e.getKey(), e.getValue()));
      }

   }

   private String seal(String name, String plain) {
      return this.cipher == null ? plain : this.cipher.encrypt(name, plain);
   }

   private String open(String name, String stored) {
      if (SecretCipher.isEncrypted(stored)) {
         if (this.cipher == null) {
            throw new IllegalStateException("O segredo " + name + " está cifrado no banco, mas MASTER_KEY não foi definida.");
         } else {
            return this.cipher.decrypt(name, stored);
         }
      } else {
         if (this.cipher != null) {
            this.repo.upsert(name, this.cipher.encrypt(name, stored));
            log.info("Segredo {} estava em texto puro e agora está cifrado no banco.", name);
         }

         return stored;
      }
   }
}
