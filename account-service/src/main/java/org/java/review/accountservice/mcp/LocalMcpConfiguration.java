package org.java.review.accountservice.mcp;

import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("mcp-local")
class LocalMcpConfiguration {

    @Bean
    McpServerCustomizer<WebMvcStreamableServerTransportProvider.Builder> loopbackMcpTransport() {
        var validator = DefaultServerTransportSecurityValidator.builder()
                .allowedHost("localhost:*")
                .allowedHost("127.0.0.1:*")
                .allowedOrigin("http://localhost:*")
                .allowedOrigin("http://127.0.0.1:*")
                .build();
        return builder -> builder.securityValidator(validator);
    }
}
