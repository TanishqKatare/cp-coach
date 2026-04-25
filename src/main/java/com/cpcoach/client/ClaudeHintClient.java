package com.cpcoach.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;
import com.cpcoach.exception.AnthropicApiException;
import com.cpcoach.model.HintLevel;
import com.cpcoach.model.Problem;
import org.springframework.stereotype.Component;

/**
 * Wraps the Anthropic Java SDK to generate progressive hints.
 *
 * Named ClaudeHintClient (not AnthropicClient) to avoid collision with
 * the SDK's own com.anthropic.client.AnthropicClient type.
 */
@Component
public class ClaudeHintClient {

    private static final Model MODEL = Model.CLAUDE_SONNET_4_6;
    private static final long MAX_TOKENS = 500L;

    private final AnthropicClient anthropicClient;

    public ClaudeHintClient(AnthropicClient anthropicClient) {
        this.anthropicClient = anthropicClient;
    }

    /**
     * Call Claude and return the hint text for the given problem and level.
     *
     * @throws AnthropicApiException if Claude returns no text content
     */
    public String generateHint(Problem problem, HintLevel level) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(MAX_TOKENS)
                .system(Prompts.SYSTEM)
                .addUserMessage(Prompts.build(problem, level))
                .build();

        Message message;
        try {
            message = anthropicClient.messages().create(params);
        } catch (Exception e) {
            throw new AnthropicApiException("Claude API call failed: " + e.getMessage(), e);
        }

        return message.content().stream()
                .filter(ContentBlock::isText)
                .findFirst()
                .map(b -> b.asText().text())
                .orElseThrow(() -> new AnthropicApiException(
                        "Claude returned no text content for level " + level));
    }
}
