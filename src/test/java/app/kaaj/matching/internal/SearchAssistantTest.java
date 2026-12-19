package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import app.kaaj.seeker.WorkShift;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;

class SearchAssistantTest {
    @Test
    void modelIsOptionalAndItsInputAndOutputAreBounded() {
        var model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(GoogleGenAiChatOptions.builder().build());
        var assistant = new SearchAssistant(TestTaxonomy.INSTANCE, new SearchLimit(60), ChatClient.builder(model), "test");
        assertThat(assistant.interpret("cook", "user", false).occupation()).isEqualTo("cook");
        verify(model, never()).call(any(Prompt.class));

        String json = """
                {"occupation":"cook","area":"Bashundhara","shift":"NIGHT","jobType":null,"wagePeriod":null}
                """;
        when(model.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(json)))))
                .thenThrow(new IllegalStateException("unavailable"));
        var change = assistant.interpret("Prepare meals after dark in Bashundhara {example} me@example.test", "user", true);
        assertThat(change.aiUsed()).isTrue();
        assertThat(change.occupation()).isEqualTo("cook");
        assertThat(change.area()).isEqualTo("Bashundhara");
        assertThat(change.shift()).isEqualTo(WorkShift.NIGHT);
        var prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getText()).contains("{example}").doesNotContain("me@example.test");

        var fallback = assistant.interpret("driver 3 km", "user", true);
        assertThat(fallback.aiUsed()).isFalse();
        assertThat(fallback.occupation()).isEqualTo("driver");
        assertThat(fallback.radiusKm()).isEqualTo(3);
    }
}
