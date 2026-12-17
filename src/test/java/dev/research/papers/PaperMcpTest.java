package dev.research.papers;

import io.modelcontextprotocol.spec.McpSchema.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.*;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class PaperMcpTest {
    @LocalServerPort int port;
    @MockitoBean PassageStore store;
    @MockitoBean ChatModel model;
    @Autowired ToolController controller;
    final UUID id = new UUID(0, 1);

    @Test void discoversAndInvokesBothTools() {
        when(store.page(id, 2)).thenReturn(List.of("Part A", " and B"));
        when(store.search(id, "sample", 5, true)).thenReturn(List.of(
                new PassageStore.Hit(id, 2, 0, "sample size", .8)));
        try (var client = ToolController.connect(port)) {
            client.initialize();
            assertEquals(List.of("lookup_page", "search_paper"),
                    client.listTools().tools().stream().map(Tool::name).sorted().toList());
            var page = client.callTool(new CallToolRequest("lookup_page", Map.of("paper", id.toString(), "page", 2)));
            assertTrue(((TextContent) page.content().getFirst()).text().contains("Part A and B"));
            var hits = client.callTool(new CallToolRequest("search_paper", Map.of("paper", id.toString(), "query", "sample")));
            assertTrue(((TextContent) hits.content().getFirst()).text().contains("sample size"));
            assertTrue(client.callTool(new CallToolRequest("lookup_page", Map.of("paper", id.toString(), "page", 0))).isError());
        }
    }

    private Object route(UUID chosen, int count) throws Exception {
        var call = new AssistantMessage.ToolCall("1", "function", "lookup_page",
                "{\"paper\":\"" + chosen + "\",\"page\":2}");
        var message = new AssistantMessage("", Map.of(), Collections.nCopies(count, call));
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(message))));
        var http = new MockHttpServletRequest();
        http.setLocalPort(port);
        return controller.route(new ToolController.Request(id, "Read page 2"), http);
    }

    @Test void acceptsOneScopedCall() throws Exception {
        when(store.page(id, 2)).thenReturn(List.of("Evidence"));
        assertTrue(route(id, 1).toString().contains("Evidence"));
        verify(store).page(id, 2);
    }

    @Test void rejectsMultipleAndCrossPaperCalls() {
        assertThrows(ResponseStatusException.class, () -> route(id, 2));
        assertThrows(ResponseStatusException.class, () -> route(new UUID(0, 2), 1));
        verifyNoInteractions(store);
    }
}
