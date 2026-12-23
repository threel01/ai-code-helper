package com.componse.aicodehelper.ai.model;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.Assert;

import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "langchain4j.community.dashscope.chat-model")
@Data
public class QwenChatModelConfig {
    private String modelName;
    private String apiKey;
    @Value("${model.compatible-base-url:https://dashscope.aliyuncs.com/compatible-mode/v1}")
    private String baseUrl;
    @Resource
    private ChatModelListener chatModelListener;

    @Bean
    public ChatModel myQwenChatModel() {
        validateConfiguration(apiKey, modelName);
        return OpenAiChatModel.builder()
                .apiKey(apiKey)
                .modelName(modelName)
                .baseUrl(baseUrl)
                .listeners(List.of(chatModelListener))
                .build();
    }

    @Bean
    public StreamingChatModel compatibleStreamingChatModel(
            @Value("${langchain4j.community.dashscope.streaming-chat-model.api-key}") String apiKey,
            @Value("${langchain4j.community.dashscope.streaming-chat-model.model-name}") String modelName) {
        validateConfiguration(apiKey, modelName);
        return OpenAiStreamingChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(modelName)
                .build();
    }

    private void validateConfiguration(String apiKey, String modelName) {
        Assert.hasText(baseUrl, "Model base URL must not be empty");
        Assert.hasText(apiKey, "Model API key must not be empty");
        Assert.hasText(modelName, "Model name must not be empty");
    }

}
