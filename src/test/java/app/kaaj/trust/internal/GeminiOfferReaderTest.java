package app.kaaj.trust.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.core.io.ClassPathResource;

class GeminiOfferReaderTest {
    private final ChatModel model = mock(ChatModel.class);

    @Test
    void structuredOutputIsParsedWithNoLiveProvider() {
        String json = """
                {"findings":[{"reason":"COST","quote":"materials contribution"}]}
                """;
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(json)))));
        var reading = reader(true, Duration.ofSeconds(5)).read("Job {title} with a materials contribution.");
        assertThat(reading.orElseThrow().findings())
                .containsExactly(new OfferReader.Evidence(OfferReader.Reason.COST, "materials contribution"));
    }

    @Test
    void disabledOrSlowProviderLeavesTheRulesAvailable() {
        assertThat(reader(false, Duration.ofSeconds(1)).read("Example")).isEmpty();
        verify(model, never()).call(any(Prompt.class));
        when(model.call(any(Prompt.class))).thenAnswer(invocation -> {
            Thread.sleep(5000);
            return null;
        });
        assertThat(reader(true, Duration.ofMillis(50)).read("Example")).isEmpty();
    }

    private GeminiOfferReader reader(boolean enabled, Duration timeout) {
        when(model.getOptions()).thenReturn(GoogleGenAiChatOptions.builder().build());
        return new GeminiOfferReader(ChatClient.builder(model), new ClassPathResource("prompts/offer-check-system.st"),
                "test-key", enabled, timeout);
    }
}
