package com.cpcoach.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;
import com.cpcoach.exception.AnthropicApiException;
import com.cpcoach.model.HintLevel;
import com.cpcoach.model.Language;
import com.cpcoach.model.Problem;
import com.cpcoach.model.Verdict;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Wraps the Anthropic Java SDK.
 *
 * Named ClaudeClient (not AnthropicClient) to avoid collision with the
 * SDK's own com.anthropic.client.AnthropicClient type.
 *
 * Supports two operations:
 *   - generateHint        (Weekend 1 — progressive hints)
 *   - analyzeSubmission   (Weekend 2 — submission failure analysis)
 */
@Component
public class ClaudeClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);

    private static final Model MODEL           = Model.CLAUDE_SONNET_4_6;
    private static final long  HINT_TOKENS     = 1024L;
    private static final long  ANALYSIS_TOKENS = 1024L;

    private final AnthropicClient anthropicClient;

    public ClaudeClient(AnthropicClient anthropicClient) {
        this.anthropicClient = anthropicClient;
    }

    // -------------------------------------------------------------------------
    // Weekend 1 — progressive hints
    // -------------------------------------------------------------------------

    /**
     * Generate a coaching hint for a problem at the given level.
     *
     * @param problemStatement optional — null/blank means "not provided";
     *                         required for recent contests not in Claude's training data
     * @throws AnthropicApiException if the API call fails or returns no text
     */
    public String generateHint(Problem problem, HintLevel level, String problemStatement) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(HINT_TOKENS)
                .system(Prompts.SYSTEM)
                .addUserMessage(Prompts.build(problem, level, problemStatement))
                .build();

        return callAndExtract(params, "hint level=" + level);
    }

    // -------------------------------------------------------------------------
    // Weekend 2 — submission failure analysis
    // -------------------------------------------------------------------------

    /**
     * Analyse a failed submission and return a raw JSON string matching
     * the AnalysisPrompts schema.
     *
     * @param failingTest       optional — may be null or blank
     * @param problemStatement  auto-fetched from CF; null if scrape failed
     * @param editorial         auto-fetched from editorial blog; null if unavailable
     * @param referenceSources  accepted submissions in the same language; may be empty
     * @throws AnthropicApiException if the API call fails or returns no text
     */
    public String analyzeSubmission(Problem problem,
                                    String sourceCode,
                                    Language language,
                                    Verdict verdict,
                                    String failingTest,
                                    String problemStatement,
                                    String editorial,
                                    List<String> referenceSources) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(ANALYSIS_TOKENS)
                .system(AnalysisPrompts.SYSTEM)
                .addUserMessage(AnalysisPrompts.build(
                        problem, sourceCode, language, verdict,
                        failingTest, problemStatement, editorial, referenceSources))
                .build();

        // stripFences handles the rare case where Claude wraps JSON in ``` despite
        // instructions. Logging is inside stripFences so frequent hits are visible.
        return AnalysisPrompts.stripFences(
                callAndExtract(params, "submission analysis verdict=" + verdict));
    }

    // -------------------------------------------------------------------------
    // Shared
    // -------------------------------------------------------------------------

    private String callAndExtract(MessageCreateParams params, String context) {
        Message message;
        try {
            message = anthropicClient.messages().create(params);
        } catch (Exception e) {
            throw new AnthropicApiException(
                    "Claude API call failed [" + context + "]: " + e.getMessage(), e);
        }

        return message.content().stream()
                .filter(ContentBlock::isText)
                .findFirst()
                .map(b -> b.asText().text())
                .orElseThrow(() -> new AnthropicApiException(
                        "Claude returned no text content [" + context + "]"));
    }
}
