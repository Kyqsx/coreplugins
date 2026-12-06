package br.com.coreplugins.server.config;

import br.com.coreplugins.server.service.ClientIp;
import org.springframework.stereotype.Component;

@Component
public class ClientIpConfig {
   public ClientIpConfig(LicenseProperties props) {
      ClientIp.setTrustCloudflare(props.trustCloudflare());
   }
}
