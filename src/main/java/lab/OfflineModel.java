package lab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Local OpenAI-compatible fixture for the two known demo orders. */
final class OfflineModel implements AutoCloseable {
    private final ObjectMapper json = new ObjectMapper();
    private final HttpServer server;
    private String order;
    private String expected;
    private int requests;
    private String failure;

    OfflineModel() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", this::reply);
        server.start();
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    synchronized void begin(String orderId) {
        order = orderId;
        expected = "TEST-123".equals(orderId) ? OrderAgent.FOUND : OrderAgent.MISSING;
        requests = 0;
        failure = null;
    }

    synchronized void verify(String answer, int toolCalls) {
        check(failure == null, failure);
        check(requests == 2, "Expected two model requests");
        check(toolCalls == 1, "Expected one Java tool call");
        check(expected.equals(answer), "Final answer differs from the tool result");
    }

    private synchronized void reply(HttpExchange exchange) throws IOException {
        try (exchange) {
            try {
                check("POST".equals(exchange.getRequestMethod()), "Expected POST");
                JsonNode input = json.readTree(exchange.getRequestBody());
                Map<String, ?> choice = switch (++requests) {
                    case 1 -> toolRequest(input);
                    case 2 -> finalAnswer(input);
                    default -> throw new IllegalStateException("Unexpected extra model request");
                };
                send(exchange, 200, Map.of("id", "chatcmpl-offline", "object", "chat.completion", "created", 1,
                        "model", "test-model", "choices", List.of(choice)));
            } catch (RuntimeException | IOException e) {
                failure = e.getMessage();
                send(exchange, 400, Map.of("error", Map.of("message", "Offline fixture rejected the request")));
            }
        }
    }

    private Map<String, ?> toolRequest(JsonNode input) throws IOException {
        boolean hasOrderTool = false;
        for (JsonNode tool : input.path("tools")) {
            var fn = tool.path("function");
            if ("lookup_order".equals(fn.path("name").asText()) &&
                    fn.path("parameters").path("properties").has("orderId")) {
                hasOrderTool = true;
            }
        }
        check(hasOrderTool, "Request did not declare lookup_order(orderId)");
        check(input.path("messages").toString().contains(order), "Expected order ID in user message");
        var function = Map.of("name", "lookup_order", "arguments", json.writeValueAsString(Map.of("orderId", order)));
        var call = Map.of("id", "call_demo", "type", "function", "function", function);
        return Map.of("index", 0, "finish_reason", "tool_calls",
                "message", Map.of("role", "assistant", "tool_calls", List.of(call)));
    }

    private Map<String, ?> finalAnswer(JsonNode input) {
        for (JsonNode message : input.path("messages")) {
            if ("tool".equals(message.path("role").asText()) && "call_demo".equals(message.path("tool_call_id").asText())) {
                String toolReply = message.path("content").isTextual()
                        ? message.path("content").asText() : message.path("content").toString();
                check(toolReply.contains(expected), "Incorrect tool result in the second model request");
                return Map.of("index", 0, "finish_reason", "stop",
                        "message", Map.of("role", "assistant", "content", expected));
            }
        }
        throw new IllegalStateException("Tool result and call ID missing from second model request");
    }

    private void send(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] body = json.writeValueAsString(value).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }

    public void close() {
        server.stop(0);
    }
}
