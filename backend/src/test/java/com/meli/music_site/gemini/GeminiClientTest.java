package com.meli.music_site.gemini;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiClientTest {

        private static final String URL = GeminiClient.BASE_URL + "/models/test-model:generateContent";

        private static final String ANSWER = """
                        {"candidates": [{"content": {"parts": [{"text": "{}"}]}}]}""";

        private MockRestServiceServer server;
        private GeminiClient client;
        private final List<Long> pauses = new ArrayList<>();

        @BeforeEach
        void setUp() {
                RestClient.Builder builder = RestClient.builder();
                server = MockRestServiceServer.bindTo(builder).build();
                client = new GeminiClient(builder, "secret", "test-model", List.of(), pauses::add); // no real waiting
        }

        @Test
        void sendsPromptWithSchemaAndReturnsTheAnswerText() {
                server.expect(requestTo(URL))
                                .andExpect(method(HttpMethod.POST))
                                .andExpect(header("x-goog-api-key", "secret"))
                                .andExpect(jsonPath("$.contents[0].parts[0].text").value("prompt"))
                                .andExpect(jsonPath("$.systemInstruction.parts[0].text").value("system"))
                                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                                .andExpect(jsonPath("$.generationConfig.responseSchema.type").value("OBJECT"))
                                .andRespond(withSuccess("""
                                                {"candidates": [{"content": {"parts": [
                                                  {"text": "thinking...", "thought": true},
                                                  {"text": "{\\"title\\": \\"The Test\\"}"}
                                                ]}, "finishReason": "STOP"}]}""", MediaType.APPLICATION_JSON));

                String json = client.generateJson("system", "prompt", Map.of("type", "OBJECT"));

                server.verify();
                assertThat(json).isEqualTo("{\"title\": \"The Test\"}");
        }

        @Test
        void invalidKeyBecomesBadGatewayNotUnauthorized() {
                server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));

                assertThatThrownBy(() -> client.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(ResponseStatusException.class,
                                                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
        }

        @Test
        void rateLimitIsPassedOn() {
                server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

                assertThatThrownBy(() -> client.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(ResponseStatusException.class,
                                                e -> assertThat(e.getStatusCode())
                                                                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        }

        @Test
        void missingKeyFailsWithoutCallingGemini() {
                GeminiClient unconfigured = new GeminiClient(RestClient.builder(), "", "test-model", List.of(),
                                pauses::add);

                assertThatThrownBy(() -> unconfigured.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(ResponseStatusException.class,
                                                e -> assertThat(e.getStatusCode())
                                                                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        }

        @Test
        void highDemandIsRetriedUntilGeminiAnswers() {
                server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
                server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
                server.expect(requestTo(URL)).andRespond(withSuccess(ANSWER, MediaType.APPLICATION_JSON));

                assertThat(client.generateJson("s", "p", Map.of())).isEqualTo("{}");

                server.verify();
                assertThat(pauses).hasSize(2);
                long first = GeminiClient.FIRST_BACKOFF_MS;
                assertThat(pauses.get(0)).isBetween(first, first * 3 / 2); // backoff + up to 50 % jitter
                assertThat(pauses.get(1)).isBetween(first * 2, first * 2 * 3 / 2); // doubled
        }

        @Test
        void givesUpAsOverloadedAfterMaxAttempts() {
                server.expect(ExpectedCount.times(GeminiClient.MAX_ATTEMPTS), requestTo(URL))
                                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

                assertThatThrownBy(() -> client.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(GeminiException.class, e -> {
                                        assertThat(e.getGeminiReason()).isEqualTo(GeminiException.Reason.OVERLOADED);
                                        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                                });
                server.verify();
                assertThat(pauses).hasSize(GeminiClient.MAX_ATTEMPTS - 1);
        }

        @Test
        void otherErrorsAreNotRetried() {
                server.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

                assertThatThrownBy(() -> client.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(GeminiException.class,
                                                e -> assertThat(e.getGeminiReason())
                                                                .isEqualTo(GeminiException.Reason.FAILED));
                server.verify();
                assertThat(pauses).isEmpty();
        }

        @Test
        void sendsThinkingLevelAndRetriesWithoutItWhenTheModelRejectsIt() {
                server.expect(requestTo(URL))
                                .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingLevel").value("low"))
                                .andExpect(jsonPath("$.generationConfig.maxOutputTokens").value(1000))
                                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
                server.expect(requestTo(URL))
                                .andExpect(jsonPath("$.generationConfig.thinkingConfig").doesNotExist())
                                .andExpect(jsonPath("$.generationConfig.maxOutputTokens").value(1000))
                                .andRespond(withSuccess(ANSWER, MediaType.APPLICATION_JSON));

                assertThat(client.generate("s", "p", Map.of(), new GeminiClient.Options(null, "low", 1000, null))
                                .json()).isEqualTo("{}");
                server.verify();
        }

        @Test
        void busySlowOrRateLimitedModelsAreSkippedAlongTheChainWithoutWaiting() {
                RestClient.Builder builder = RestClient.builder();
                MockRestServiceServer chainServer = MockRestServiceServer.bindTo(builder).build();
                GeminiClient withFallbacks = new GeminiClient(builder, "secret", "test-model",
                                List.of("spare-model", " ", "lite-model", "last-model"), pauses::add);
                chainServer.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
                chainServer.expect(requestTo(modelUrl("spare-model"))).andRespond(request -> {
                        throw new java.net.SocketTimeoutException("Read timed out");
                });
                chainServer.expect(requestTo(modelUrl("lite-model"))).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
                chainServer.expect(requestTo(modelUrl("last-model")))
                                .andRespond(withSuccess(ANSWER, MediaType.APPLICATION_JSON));

                GeminiClient.Answer answer = withFallbacks.generate("s", "p", Map.of(), GeminiClient.Options.DEFAULT);

                assertThat(answer).isEqualTo(new GeminiClient.Answer("{}", "last-model"));
                chainServer.verify();
                assertThat(pauses).isEmpty();
        }

        @Test
        void whenAllModelsAreBusyItFailsAsOverloadedAndOtherErrorsStopTheChain() {
                RestClient.Builder builder = RestClient.builder();
                MockRestServiceServer chainServer = MockRestServiceServer.bindTo(builder).build();
                GeminiClient withFallbacks = new GeminiClient(builder, "secret", "test-model",
                                List.of("spare-model"), pauses::add);
                chainServer.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
                chainServer.expect(requestTo(modelUrl("spare-model"))).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
                chainServer.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));

                assertThatThrownBy(() -> withFallbacks.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(GeminiException.class, e -> assertThat(e.getGeminiReason())
                                                .isEqualTo(GeminiException.Reason.OVERLOADED));
                assertThatThrownBy(() -> withFallbacks.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(GeminiException.class, e -> assertThat(e.getGeminiReason())
                                                .isEqualTo(GeminiException.Reason.FAILED));
                chainServer.verify();
        }

        private static String modelUrl(String model) {
                return GeminiClient.BASE_URL + "/models/" + model + ":generateContent";
        }

        @Test
        void optionsCanPickAnotherModel() {
                server.expect(requestTo(GeminiClient.BASE_URL + "/models/fast-model:generateContent"))
                                .andRespond(withSuccess(ANSWER, MediaType.APPLICATION_JSON));

                assertThat(client.generate("s", "p", Map.of(), new GeminiClient.Options("fast-model", null, null, null))
                                .json()).isEqualTo("{}");
                server.verify();
        }

        @Test
        void cutOffAnswerFailsInsteadOfReturningBrokenJson() {
                server.expect(requestTo(URL)).andRespond(
                                withSuccess("""
                                                {"candidates": [{"content": {"parts": [{"text": "{\\"tracks\\": [{"}]}, "finishReason": "MAX_TOKENS"}],
                                                 "usageMetadata": {"promptTokenCount": 10, "candidatesTokenCount": 1000, "thoughtsTokenCount": 5}}""",
                                                MediaType.APPLICATION_JSON));

                assertThatThrownBy(() -> client.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(GeminiException.class,
                                                e -> assertThat(e.getGeminiReason())
                                                                .isEqualTo(GeminiException.Reason.FAILED));
        }

        @Test
        void timeoutIsNotRetried() {
                server.expect(ExpectedCount.once(), requestTo(URL)).andRespond(request -> {
                        throw new java.net.SocketTimeoutException("Read timed out");
                });

                assertThatThrownBy(() -> client.generateJson("s", "p", Map.of()))
                                .isInstanceOfSatisfying(GeminiException.class,
                                                e -> assertThat(e.getGeminiReason())
                                                                .isEqualTo(GeminiException.Reason.OVERLOADED));
                server.verify();
                assertThat(pauses).isEmpty();
        }

        record Answer(String title) {
        }

        @Test
        void readAnswerParsesJsonAndInvalidJsonFailsAsGeminiError() {
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();

                assertThat(GeminiClient.readAnswer(mapper, "{\"title\": \"x\"}", Answer.class)).isEqualTo(new Answer("x"));
                assertThatThrownBy(() -> GeminiClient.readAnswer(mapper, "not json", Answer.class))
                                .isInstanceOfSatisfying(GeminiException.class, e -> {
                                        assertThat(e.getGeminiReason()).isEqualTo(GeminiException.Reason.FAILED);
                                        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
                                });
        }

        @Test
        void codeFencesAreStripped() {
                assertThat(GeminiClient.stripCodeFence("```json\n{\"a\":1}\n```")).isEqualTo("{\"a\":1}");
                assertThat(GeminiClient.stripCodeFence("{\"a\":1}")).isEqualTo("{\"a\":1}");
        }
}
