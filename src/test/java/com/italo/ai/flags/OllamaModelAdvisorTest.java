package com.italo.ai.flags;

import com.italo.ai.memory.service.MemoryExtractor;
import org.junit.jupiter.api.Test;
import com.italo.ai.tools.TimeTool;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OllamaModelAdvisorTest {

    @Test
    void changesModelOnExistingClientsAndRestoresDefaultOnRollback() {
        var url = "https://flags.example/api/v1/flags/";
        var http = RestClient.builder().baseUrl(url);
        var server = MockRestServiceServer.bindTo(http).build();
        server.expect(requestTo(url)).andRespond(withSuccess(flag(true, "first:latest"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withSuccess(flag(true, "second:latest"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withServiceUnavailable());
        server.expect(requestTo(url)).andRespond(withSuccess(flag(true, "unknown:latest"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withSuccess(flag(false, "second:latest"), MediaType.APPLICATION_JSON));

        var flags = new FlagsmithFlags(http.build(), event -> {});
        var ollamaHttp = RestClient.builder();
        var ollama = MockRestServiceServer.bindTo(ollamaHttp).build();
        var chatUrl = "http://ollama.example/api/chat";
        ollama.expect(requestTo(chatUrl))
                .andExpect(jsonPath("$.model").value("first:latest"))
                .andExpect(jsonPath("$.tools[0].function.name").value("getLocalDateTime"))
                .andRespond(withSuccess("""
                        {"model":"first:latest","message":{"role":"assistant","tool_calls":[
                        {"function":{"name":"getLocalDateTime","arguments":{}}}]},"done":true}
                        """, MediaType.APPLICATION_JSON));
        expectChat(ollama, chatUrl, "first:latest");
        ollama.expect(requestTo(chatUrl))
                .andExpect(jsonPath("$.model").value("second:latest"))
                .andExpect(jsonPath("$.options.temperature").value(0.0))
                .andRespond(withSuccess(response("second:latest"), MediaType.APPLICATION_JSON));
        expectChat(ollama, chatUrl, "second:latest");
        expectChat(ollama, chatUrl, "default:latest");
        expectChat(ollama, chatUrl, "default:latest");

        var model = OllamaChatModel.builder()
                .ollamaApi(OllamaApi.builder().baseUrl("http://ollama.example")
                        .restClientBuilder(ollamaHttp).build())
                .options(OllamaChatOptions.builder().model("default:latest").build())
                .build();
        var builder = ChatClient.builder(model);
        new FlagsmithConfiguration().ollamaModelCustomizer(flags, "first:latest, second:latest").customize(builder);
        var chat = builder.clone().defaultTools(new TimeTool()).build();
        var extractor = new MemoryExtractor(builder);

        flags.refresh();
        chat.prompt().user("Olá").call().content();
        flags.refresh();
        extractor.extract("Eu gosto de café.");
        flags.refresh();
        chat.prompt().user("Olá").call().content();
        flags.refresh();
        chat.prompt().user("Olá").call().content();
        flags.refresh();
        chat.prompt().user("Olá").call().content();

        server.verify();
        ollama.verify();
        assertThat(flags.isEnabled("ollama_chat_model", true)).isFalse();
    }

    private void expectChat(MockRestServiceServer ollama, String url, String model) {
        ollama.expect(requestTo(url))
                .andExpect(jsonPath("$.model").value(model))
                .andRespond(withSuccess(response(model), MediaType.APPLICATION_JSON));
    }

    private String response(String model) {
        return """
                {"model":"%s","message":{"role":"assistant","content":"{\\"memories\\":[]}"},"done":true}
                """.formatted(model);
    }

    private String flag(boolean enabled, String model) {
        return """
                [{"id":1,"feature":{"id":10,"name":"ollama_chat_model"},
                  "enabled":%s,"feature_state_value":"%s"}]
                """.formatted(enabled, model);
    }
}
