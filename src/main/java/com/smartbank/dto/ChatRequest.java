package com.smartbank.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(@NotBlank(message = "Enter a message") @Size(max = 2000, message = "Message is too long") String message) {}
