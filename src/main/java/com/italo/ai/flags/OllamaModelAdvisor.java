package com.italo.ai.flags;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.ollama.api.OllamaChatOptions;

import java.util.Set;

record OllamaModelAdvisor(FlagsmithFlags flags, Set<String> allowedModels) implements CallAdvisor {

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        var model = flags.value("ollama_chat_model").filter(allowedModels::contains);
        if (model.isEmpty()) {
            return chain.nextCall(request);
        }

        var prompt = request.prompt();
        var options = OllamaChatOptions.builder();
        if (prompt.getOptions() != null) {
            options.combineWith(prompt.getOptions().mutate());
        }
        var updated = prompt.mutate()
                .chatOptions(options.model(model.orElseThrow()).build())
                .build();
        return chain.nextCall(request.mutate().prompt(updated).build());
    }

    @Override
    public String getName() {
        return "Flagsmith Ollama model";
    }

    @Override
    public int getOrder() {
        // Resolve the model once, before tool calling can invoke the model repeatedly.
        return ToolCallingAdvisor.DEFAULT_ORDER - 1;
    }
}
