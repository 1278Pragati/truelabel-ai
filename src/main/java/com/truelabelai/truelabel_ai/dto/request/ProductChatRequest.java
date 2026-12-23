package com.truelabelai.truelabel_ai.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request payload for asking the AI assistant a question about a food product")
public class ProductChatRequest {

    @NotBlank(message = "Message must not be blank")
    @Size(max = 1000, message = "Message must not exceed 1000 characters")
    @Schema(description = "User's question about the product", example = "Is this okay as an everyday snack?")
    private String message;

    @Valid
    @Size(max = 12, message = "Conversation history is capped at 12 turns")
    @Schema(description = "Optional recent chat history for follow-up context")
    private List<ChatTurn> history;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatTurn {
        @NotBlank
        private String role;

        @NotBlank
        @Size(max = 1500)
        private String content;
    }
}
