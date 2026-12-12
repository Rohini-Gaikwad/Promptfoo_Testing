package com.smartbank.controller;

import com.smartbank.dto.ChatRequest;
import com.smartbank.dto.ChatResponse;
import com.smartbank.dto.HealthResponse;
import com.smartbank.service.BankingChatService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

@RestController
public class ChatController {
    private final BankingChatService chatService;
    private final String model;

    public ChatController(BankingChatService chatService, @Value("${gemini.model:gemini-3.8-flash}") String model) {
        this.chatService = chatService;
        this.model = model;
    }

    @GetMapping("/health")
    public HealthResponse health() { return new HealthResponse("healthy", "SmartBank", model); }

    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request,
                             @RequestHeader(value = HttpHeaders.AUTHORIZATION, defaultValue = "") String authorization) {
        return chatService.chat(request.message(), authorization);
    }
}
