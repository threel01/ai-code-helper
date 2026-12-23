package com.componse.aicodehelper;

import dev.langchain4j.community.dashscope.spring.Properties;
import com.componse.aicodehelper.ai.model.QwenChatModelConfig;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;



@SpringBootTest
class AiCodeHelperApplicationTests {

    @Autowired
    private Properties properties;

    @Test
    void contextLoads() {

    }

    @Test
    void compatibleModelsUseConfiguredModelName() {
        QwenChatModelConfig config = new QwenChatModelConfig();
        ReflectionTestUtils.setField(config, "baseUrl", "http://localhost:12345/v1");
        ReflectionTestUtils.setField(config, "apiKey", "test-key");
        ReflectionTestUtils.setField(config, "modelName", "test-chat-model");
        ReflectionTestUtils.setField(config, "chatModelListener", mock(ChatModelListener.class));

        assertEquals("test-chat-model", config.myQwenChatModel().defaultRequestParameters().modelName());
        assertEquals("test-stream-model", config.compatibleStreamingChatModel("test-key", "test-stream-model")
                .defaultRequestParameters().modelName());
    }

    @Test
    void compatibleModelsRejectMissingConfiguration() {
        QwenChatModelConfig config = new QwenChatModelConfig();
        ReflectionTestUtils.setField(config, "baseUrl", "http://localhost:12345/v1");

        assertThrows(IllegalArgumentException.class, () -> config.compatibleStreamingChatModel("", "model"));
        assertThrows(IllegalArgumentException.class, () -> config.compatibleStreamingChatModel("key", ""));
        assertThrows(IllegalArgumentException.class, config::myQwenChatModel);
        ReflectionTestUtils.setField(config, "baseUrl", "");
        assertThrows(IllegalArgumentException.class, () -> config.compatibleStreamingChatModel("key", "model"));
    }

    @Test
    void compatibleModelsSendConfiguredFieldsAndTools() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        LinkedBlockingQueue<JsonNode> requests = new LinkedBlockingQueue<>();
        LinkedBlockingQueue<String> authorizations = new LinkedBlockingQueue<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requests.add(objectMapper.readTree(exchange.getRequestBody()));
            authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            String body = "{\"id\":\"test\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"ok\"},\"finish_reason\":\"stop\"}]}";
            if (requests.peek().path("stream").asBoolean()) {
                body = "data: {\"id\":\"test\",\"choices\":[{\"index\":0,\"delta\":{\"content\":\"ok\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n";
                exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            } else {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            QwenChatModelConfig config = new QwenChatModelConfig();
            ReflectionTestUtils.setField(config, "baseUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
            ReflectionTestUtils.setField(config, "apiKey", "chat-key");
            ReflectionTestUtils.setField(config, "modelName", "chat-model");
            ReflectionTestUtils.setField(config, "chatModelListener", mock(ChatModelListener.class));
            assertEquals("ok", config.myQwenChatModel().chat("hello"));
            JsonNode chatRequest = requests.poll(5, TimeUnit.SECONDS);
            assertEquals("Bearer chat-key", authorizations.poll(5, TimeUnit.SECONDS));
            assertEquals("chat-model", chatRequest.path("model").asText());
            assertEquals("hello", chatRequest.path("messages").get(0).path("content").asText());

            CompletableFuture<ChatResponse> response = new CompletableFuture<>();
            ChatRequest request = ChatRequest.builder()
                    .messages(UserMessage.from("hello stream"))
                    .toolSpecifications(ToolSpecification.builder().name("lookup").build())
                    .build();
            config.compatibleStreamingChatModel("stream-key", "stream-model").chat(request, new StreamingChatResponseHandler() {
                @Override
                public void onPartialResponse(String partialResponse) {
                }

                @Override
                public void onCompleteResponse(ChatResponse chatResponse) {
                    response.complete(chatResponse);
                }

                @Override
                public void onError(Throwable error) {
                    response.completeExceptionally(error);
                }
            });
            assertEquals("ok", response.get(10, TimeUnit.SECONDS).aiMessage().text());
            JsonNode streamRequest = requests.poll(5, TimeUnit.SECONDS);
            assertEquals("Bearer stream-key", authorizations.poll(5, TimeUnit.SECONDS));
            assertEquals("stream-model", streamRequest.path("model").asText());
            assertEquals("hello stream", streamRequest.path("messages").get(0).path("content").asText());
            assertTrue(streamRequest.path("stream").asBoolean());
            assertEquals("lookup", streamRequest.path("tools").get(0).path("function").path("name").asText());
        } finally {
            server.stop(0);
        }
    }

}
