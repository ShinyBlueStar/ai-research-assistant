package dev.research.papers;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.*;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.transport.HttpServletSseServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.*;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.*;
import java.util.*;

@Configuration
@Profile("local")
public class PaperMcp {
    @Bean
    HttpServletSseServerTransportProvider transport(ObjectMapper json) {
        return new HttpServletSseServerTransportProvider(json, "/mcp/message");
    }

    @Bean
    ServletRegistrationBean<HttpServletSseServerTransportProvider> endpoints(HttpServletSseServerTransportProvider transport) {
        var servlet = new ServletRegistrationBean<>(transport, "/sse", "/mcp/message");
        servlet.setAsyncSupported(true);
        return servlet;
    }

    @Bean(destroyMethod = "close")
    McpSyncServer paperServer(HttpServletSseServerTransportProvider transport, PassageStore store, ObjectMapper json) {
        return McpServer.sync(transport).serverInfo("papers", "1.0")
                .capabilities(ServerCapabilities.builder().tools(false).build())
                .tools(tool("search_paper", "Search one paper by topic", "query",
                                "{\"type\":\"string\",\"maxLength\":500}", store, json),
                       tool("lookup_page", "Read a specific one-based page in a paper", "page",
                                "{\"type\":\"integer\",\"minimum\":1,\"maximum\":100}", store, json))
                .build();
    }

    private SyncToolSpecification tool(String name, String description, String field, String type,
                                       PassageStore store, ObjectMapper json) {
        var schema = """
                {"type":"object","properties":{"paper":{"type":"string","format":"uuid"},"%s":%s},
                 "required":["paper","%s"],"additionalProperties":false}
                """.formatted(field, type, field);
        return new SyncToolSpecification(new Tool(name, description, schema), (exchange, args) -> {
            try {
                if (!args.keySet().equals(Set.of("paper", field))) throw new IllegalArgumentException();
                var paper = UUID.fromString((String) args.get("paper"));
                Object result;
                if (field.equals("query") && args.get(field) instanceof String q && !q.isBlank() && q.length() <= 500) {
                    result = store.search(paper, q, 5, true);
                } else if (field.equals("page") && args.get(field) instanceof Integer p && p >= 1 && p <= 100) {
                    String text = String.join("", store.page(paper, p));
                    result = Map.of("paper", paper, "page", p, "text", text.substring(0, Math.min(12000, text.length())),
                            "truncated", text.length() > 12000);
                } else throw new IllegalArgumentException();
                return new CallToolResult(json.writeValueAsString(result), false);
            } catch (Exception ex) {
                return new CallToolResult("Invalid arguments or unavailable paper data", true);
            }
        });
    }
}
