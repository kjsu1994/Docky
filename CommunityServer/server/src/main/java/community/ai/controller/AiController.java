package community.ai.controller;

import community.ai.dto.AiChatDto;
import community.ai.service.OllamaChatService;
import community.common.dto.SingleResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

@Validated
@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class AiController {

    private final OllamaChatService ollamaChatService;

    @PostMapping("/chat")
    public ResponseEntity<SingleResponseDto<AiChatDto.ChatResponse>> chat(
            @Valid @RequestBody AiChatDto.ChatRequest request) {
        return ResponseEntity.ok(new SingleResponseDto<>(ollamaChatService.chat(request)));
    }
}
