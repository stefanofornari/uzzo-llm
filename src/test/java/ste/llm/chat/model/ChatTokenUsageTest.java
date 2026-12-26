package ste.llm.chat.model;

import static org.assertj.core.api.BDDAssertions.then;

import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.Test;

class ChatTokenUsageTest {

    @Test
    void carries_the_context_token_count() {
        final ChatTokenUsage usage = new ChatTokenUsage(10, 20, 30, 7);

        then(usage.inputTokenCount()).isEqualTo(10);
        then(usage.outputTokenCount()).isEqualTo(20);
        then(usage.totalTokenCount()).isEqualTo(30);
        then(usage.contextTokenCount()).isEqualTo(7);
    }

    @Test
    void add_sums_counts_and_takes_the_context_of_the_argument() {
        final ChatTokenUsage sum = new ChatTokenUsage(10, 20, 30, 10).add(new ChatTokenUsage(5, 1, 6, 15));

        then(sum).isEqualTo(new ChatTokenUsage(15, 21, 36, 15));
    }

    @Test
    void add_keeps_its_context_when_the_argument_has_none() {
        then(new ChatTokenUsage(10, 20, 30, 10).add(new TokenUsage(5, 1, 6)))
            .isEqualTo(new ChatTokenUsage(15, 21, 36, 10));
        then(new ChatTokenUsage(10, 20, 30, 10).add(null))
            .isEqualTo(new ChatTokenUsage(10, 20, 30, 10));
    }

    @Test
    void sum_with_a_plain_usage_keeps_the_chat_usage_type() {
        then(TokenUsage.sum(new TokenUsage(5, 1, 6), new ChatTokenUsage(10, 20, 30, 10)))
            .isInstanceOf(ChatTokenUsage.class)
            .isEqualTo(new ChatTokenUsage(15, 21, 36, 10));
    }

    @Test
    void equality_includes_the_context() {
        then(new ChatTokenUsage(1, 2, 3, 4)).isEqualTo(new ChatTokenUsage(1, 2, 3, 4))
            .isNotEqualTo(new ChatTokenUsage(1, 2, 3, 5))
            .isNotEqualTo(new TokenUsage(1, 2, 3));
        then(new ChatTokenUsage(1, 2, 3, 4)).hasSameHashCodeAs(new ChatTokenUsage(1, 2, 3, 4));
    }
}
