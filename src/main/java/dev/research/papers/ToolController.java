package dev.research.papers;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.*;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.spec.McpSchema.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.time.Duration;
import java.util.*;

@RestController
@Profile("local")
public class ToolController {
    private final ChatModel model;
    private final ObjectMapper json;

    public ToolController(ChatModel model, ObjectMapper json) {
        this.model = model;
        this.json = json;
    }

    static McpSyncClient connect(int port) {
        return McpClient.sync(new HttpClientSseClientTransport("http://127.0.0.1:" + port))
                .requestTimeout(Duration.ofSeconds(15)).build();
    }

    public record Request(UUID paper, String question) {}

    @PostMapping("/api/v1/tools")
    public Object route(@RequestBody Request request, HttpServletRequest http) throws IOException {
        if (request.paper() == null || request.question() == null || request.question().isBlank()
                || request.question().length() > 500) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        try (var client = connect(http.getLocalPort())) {
            client.initialize();
            var tools = new HashMap<String, ToolCallback>();
            for (var tool : client.listTools().tools()) {
                if (!Set.of("search_paper", "lookup_page").contains(tool.name())) continue;
                var definition = ToolDefinition.builder().name(tool.name()).description(tool.description())
                        .inputSchema(json.writeValueAsString(tool.inputSchema())).build();
                tools.put(tool.name(), new ToolCallback() {
                    public ToolDefinition getToolDefinition() { return definition; }

                    public String call(String input) {
                        try {
                            var args = json.readValue(input, new com.fasterxml.jackson.core.type.TypeReference<Map<String,Object>>() {});
                            if (!request.paper().toString().equals(args.get("paper"))) throw invalid();
                            var result = client.callTool(new CallToolRequest(tool.name(), args));
                            if (Boolean.TRUE.equals(result.isError())) throw invalid();
                            return ((TextContent) result.content().getFirst()).text();
                        } catch (IOException e) {
                            throw invalid();
                        }
                    }
                });
            }
            var options = ToolCallingChatOptions.builder().internalToolExecutionEnabled(false)
                    .toolCallbacks(List.copyOf(tools.values())).build();
            var prompt = new Prompt(List.of(new SystemMessage("Choose exactly one tool for paper " + request.paper()),
                    new UserMessage(request.question())), options);
            var calls = model.call(prompt).getResult().getOutput().getToolCalls();
            if (calls.size() != 1 || !tools.containsKey(calls.getFirst().name())) throw invalid();
            var call = calls.getFirst();
            return Map.of("tool", call.name(), "result", json.readTree(tools.get(call.name()).call(call.arguments())));
        }
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
    }
}
