/*
 * Copyright 2026 the original author or authors from the Uzzo LLM project
 * (https://github.com/stefanofornari/uzzo-llm).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ste.llm.chat.model;

import dev.langchain4j.model.output.TokenUsage;
import java.util.Objects;

/**
 * The token usage of a chat: the input, output and total tokens consumed, plus
 * the tokens of the context currently in use (typically the input tokens of
 * the last request, since each request carries the whole history).
 */
public class ChatTokenUsage extends TokenUsage {

    private final Integer contextTokenCount;

    /**
     * @param inputTokenCount the input tokens, or null if unknown
     * @param outputTokenCount the output tokens, or null if unknown
     * @param totalTokenCount the total tokens, or null if unknown
     * @param contextTokenCount the tokens of the context in use, or null if unknown
     */
    public ChatTokenUsage(
        final Integer inputTokenCount, final Integer outputTokenCount,
        final Integer totalTokenCount, final Integer contextTokenCount
    ) {
        super(inputTokenCount, outputTokenCount, totalTokenCount);
        this.contextTokenCount = contextTokenCount;
    }

    /** @return the tokens of the context currently in use, or null if unknown */
    public Integer contextTokenCount() {
        return contextTokenCount;
    }

    /**
     * Sums the counts of both usages; the context in use is the one of
     * {@code that} when it is a {@link ChatTokenUsage} with a known context,
     * otherwise the one of this usage. Note that {@link TokenUsage#sum} may call
     * this method with the arguments swapped.
     *
     * @param that the usage to add
     * @return the sum, as a {@link ChatTokenUsage}
     */
    @Override
    public ChatTokenUsage add(final TokenUsage that) {
        if (that == null) {
            return this;
        }
        final Integer context = (that instanceof ChatTokenUsage chat && chat.contextTokenCount != null)
            ? chat.contextTokenCount : contextTokenCount;
        return new ChatTokenUsage(
            sum(inputTokenCount(), that.inputTokenCount()),
            sum(outputTokenCount(), that.outputTokenCount()),
            sum(totalTokenCount(), that.totalTokenCount()),
            context
        );
    }

    @Override
    public boolean equals(final Object o) {
        return super.equals(o) && Objects.equals(contextTokenCount, ((ChatTokenUsage) o).contextTokenCount);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), contextTokenCount);
    }

    @Override
    public String toString() {
        return "ChatTokenUsage { inputTokenCount = " + inputTokenCount()
            + ", outputTokenCount = " + outputTokenCount()
            + ", totalTokenCount = " + totalTokenCount()
            + ", contextTokenCount = " + contextTokenCount + " }";
    }
}
