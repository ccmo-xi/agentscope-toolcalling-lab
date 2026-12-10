/*
 * Copyright 2024-2026 the original author or authors.
 * Licensed under the Apache License, Version 2.0.
 * Pattern adapted from the AgentScope Java v2.0.5 ToolCallingExample.
 */
package lab;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import java.time.Duration;

public class OrderAgent {
    static final String FOUND = "SHIPPED: TEST-123 via Demo Express";
    static final String MISSING = "NOT_FOUND: no matching order";

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            try (var fixture = new OfflineModel()) {
                for (String order : new String[] {"TEST-123", "TEST-404"}) {
                    var tools = new OrderTools();
                    fixture.begin(order);
                    String answer = ask(fixture.baseUrl(), "offline-demo", "test-model", order, tools);
                    fixture.verify(answer, tools.calls);
                    System.out.printf("PASS %s | 1 Java tool call | result round trip | %s%n", order, answer);
                }
            }
        } else if (args.length == 2 && "--live".equals(args[0])) {
            String answer = ask(requireEnv("LLM_BASE_URL"), requireEnv("LLM_API_KEY"),
                    requireEnv("LLM_MODEL"), args[1], new OrderTools());
            System.out.println(answer);
        } else {
            throw new IllegalArgumentException("Usage: no args for offline demo, or --live ORDER_ID");
        }
    }

    private static String requireEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Set " + name + " before using --live");
        }
        return value;
    }

    private static String ask(String url, String key, String model, String order, OrderTools tools) {
        var toolkit = new Toolkit();
        toolkit.registerTool(tools);
        var agent = ReActAgent.builder()
                .name("order-demo")
                .sysPrompt("Use lookup_order for the requested order ID. Report the result without inventing details.")
                .model(OpenAIChatModel.builder().baseUrl(url).endpointPath("/v1/chat/completions")
                        .apiKey(key).modelName(model).stream(false).build())
                .toolkit(toolkit)
                .build();
        return agent.call(new UserMessage("Look up order " + order)).block(Duration.ofSeconds(30)).getTextContent();
    }

    public static class OrderTools {
        private int calls;

        @Tool(name = "lookup_order", description = "Read the shipping status for a synthetic order ID")
        public String lookupOrder(@ToolParam(name = "orderId", description = "Order ID") String orderId) {
            calls++;
            return "TEST-123".equals(orderId) ? FOUND : MISSING;
        }
    }
}
