package com.tailorcards.api.trade.llm;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DisplayName("AnthropicClient tool-use loop")
class AnthropicToolLoopTest {

    private static final String TOOL_CALL = """
            {"content":[{"type":"text","text":"Checking."},
                        {"type":"tool_use","id":"tu_1","name":"get_card","input":{"card_id":"base1-4"}}],
             "stop_reason":"tool_use","usage":{"input_tokens":100,"output_tokens":20}}
            """;
    private static final String FINAL = """
            {"content":[{"type":"text","text":"Charizard base1-4 is $928.32 market (TCGdex, updated 2026-10-08)."}],
             "stop_reason":"end_turn","usage":{"input_tokens":150,"output_tokens":30}}
            """;

    private static final List<Map<String, Object>> TOOLS = List.of(Map.of("name", "get_card", "description", "d",
            "input_schema", Map.of("type", "object")));

    private record Setup(AnthropicClient client, MockRestServiceServer server) {}

    private static Setup setup() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.anthropic.com/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        return new Setup(new AnthropicClient(builder.build(), "claude-haiku-4-5-20251001", 512), server);
    }

    @Test
    @DisplayName("Executes tool calls, returns tool_result blocks, and sums usage and cost")
    void runsToolsAndReturnsFinalText() {
        Setup s = setup();
        s.server().expect(requestTo("https://api.anthropic.com/v1/messages")).andExpect(method(HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"tools\"")))
                .andRespond(withSuccess(TOOL_CALL, MediaType.APPLICATION_JSON));
        s.server().expect(requestTo("https://api.anthropic.com/v1/messages"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"tool_use_id\":\"tu_1\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("928.32")))
                .andRespond(withSuccess(FINAL, MediaType.APPLICATION_JSON));
        List<String> calls = new ArrayList<>();

        AnthropicClient.ToolLoopResult result = s.client().runToolLoop("sys",
                List.of(Map.of("role", "user", "content", "price of base1-4?")), TOOLS,
                (name, input) -> {
                    calls.add(name + ":" + input.path("card_id").asText());
                    return "{\"usd_market_by_variant\":{\"holofoil\":928.32}}";
                }, 5);

        s.server().verify();
        assertThat(calls).containsExactly("get_card:base1-4");
        assertThat(result.text()).contains("928.32");
        assertThat(result.toolRounds()).isEqualTo(1);
        assertThat(result.hitRoundLimit()).isFalse();
        assertThat(result.failed()).isFalse();
        assertThat(result.inputTokens()).isEqualTo(250);
        assertThat(result.outputTokens()).isEqualTo(50);
        assertThat(result.costUsd()).isEqualByComparingTo("0.000500");
    }

    @Test
    @DisplayName("Stops after the maximum number of tool rounds")
    void stopsAtRoundLimit() {
        Setup s = setup();
        s.server().expect(times(3), requestTo("https://api.anthropic.com/v1/messages"))
                .andRespond(withSuccess(TOOL_CALL, MediaType.APPLICATION_JSON));

        AnthropicClient.ToolLoopResult result = s.client().runToolLoop("sys",
                List.of(Map.of("role", "user", "content", "loop")), TOOLS, (name, input) -> "{}", 2);

        s.server().verify();
        assertThat(result.toolRounds()).isEqualTo(2);
        assertThat(result.hitRoundLimit()).isTrue();
    }

    @Test
    @DisplayName("A tool exception becomes an is_error tool_result, not a crash")
    void toolErrorsAreReported() {
        Setup s = setup();
        s.server().expect(requestTo("https://api.anthropic.com/v1/messages")).andRespond(withSuccess(TOOL_CALL, MediaType.APPLICATION_JSON));
        s.server().expect(requestTo("https://api.anthropic.com/v1/messages"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"is_error\":true")))
                .andRespond(withSuccess(FINAL, MediaType.APPLICATION_JSON));

        AnthropicClient.ToolLoopResult result = s.client().runToolLoop("sys",
                List.of(Map.of("role", "user", "content", "x")), TOOLS,
                (name, input) -> { throw new IllegalStateException("boom"); }, 5);

        assertThat(result.failed()).isFalse();
    }

    @Test
    @DisplayName("Upstream failure mid-loop reports failed=true with usage so far")
    void upstreamFailure() {
        Setup s = setup();
        s.server().expect(requestTo("https://api.anthropic.com/v1/messages")).andRespond(withSuccess(TOOL_CALL, MediaType.APPLICATION_JSON));
        s.server().expect(requestTo("https://api.anthropic.com/v1/messages")).andRespond(withServerError());

        AnthropicClient.ToolLoopResult result = s.client().runToolLoop("sys",
                List.of(Map.of("role", "user", "content", "x")), TOOLS, (name, input) -> "{}", 5);

        assertThat(result.failed()).isTrue();
        assertThat(result.inputTokens()).isEqualTo(100);
    }

    @Test
    @DisplayName("Read-only tools asked for in one round run in parallel; results go back in the model's order")
    void parallelReadOnlyTools() {
        Setup s = setup();
        String threeLookups = """
                {"content":[{"type":"tool_use","id":"tu_1","name":"get_card","input":{"card_id":"a"}},
                            {"type":"tool_use","id":"tu_2","name":"get_card","input":{"card_id":"b"}},
                            {"type":"tool_use","id":"tu_3","name":"get_card","input":{"card_id":"c"}}],
                 "stop_reason":"tool_use","usage":{"input_tokens":100,"output_tokens":20}}
                """;
        s.server().expect(requestTo("https://api.anthropic.com/v1/messages"))
                .andRespond(withSuccess(threeLookups, MediaType.APPLICATION_JSON));
        s.server().expect(requestTo("https://api.anthropic.com/v1/messages"))
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern(
                        "(?s).*tool_use_id...tu_1.*result-a.*tool_use_id...tu_2.*result-b.*tool_use_id...tu_3.*result-c.*")))
                .andRespond(withSuccess(FINAL, MediaType.APPLICATION_JSON));

        long start = System.nanoTime();
        AnthropicClient.ToolLoopResult result = s.client().runToolLoop("sys",
                List.of(Map.of("role", "user", "content", "hi")), TOOLS, (name, input) -> {
                    try {
                        Thread.sleep(300);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return "result-" + input.path("card_id").asText();
                }, 5, java.util.Set.of("get_card"));
        long ms = (System.nanoTime() - start) / 1_000_000;

        assertThat(result.failed()).isFalse();
        assertThat(ms).as("three 300 ms lookups in parallel").isLessThan(800);
        s.server().verify();
    }

    @Test
    @DisplayName("Haiku 5.5: thinking blocks go back unchanged with the tool result, and stay out of the reply")
    void thinkingBlocksAreReplayed() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.anthropic.com/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.anthropic.com/v1/messages")).andRespond(withSuccess("""
                {"content":[{"type":"thinking","thinking":"","signature":"sig-1"},
                            {"type":"tool_use","id":"tu_1","name":"get_card","input":{"card_id":"base1-4"}}],
                 "stop_reason":"tool_use","usage":{"input_tokens":10,"output_tokens":5}}
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.anthropic.com/v1/messages"))
                .andExpect(jsonPath("$.messages[1].content[0].type").value("thinking"))
                .andExpect(jsonPath("$.messages[1].content[0].thinking").value(""))
                .andExpect(jsonPath("$.messages[1].content[0].signature").value("sig-1"))
                .andExpect(jsonPath("$.messages[2].content[0].tool_use_id").value("tu_1"))
                .andRespond(withSuccess("""
                        {"content":[{"type":"thinking","thinking":"private","signature":"sig-2"},{"type":"text","text":"Added it."}],
                         "stop_reason":"end_turn","usage":{"input_tokens":10,"output_tokens":5}}
                        """, MediaType.APPLICATION_JSON));

        AnthropicClient.ToolLoopResult result = new AnthropicClient(builder.build(), "claude-haiku-5-5", 1024)
                .runToolLoop("system", List.of(Map.of("role", "user", "content", "charizard")),
                        List.of(Map.of("name", "get_card")), (name, input) -> "{}", 8);

        assertThat(result.text()).isEqualTo("Added it.");
        assertThat(result.failed()).isFalse();
        server.verify();
    }
}
