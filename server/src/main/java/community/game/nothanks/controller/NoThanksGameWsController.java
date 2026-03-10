package community.game.nothanks.controller;

import community.game.nothanks.dto.NoThanksGameWsDto;
import community.game.nothanks.service.NoThanksGameService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class NoThanksGameWsController {
    private final NoThanksGameService noThanksGameService;

    @MessageMapping("/game/no-thanks/{roomId}/action")
    public void handleAction(@DestinationVariable Long roomId, NoThanksGameWsDto.ActionRequest request) {
        noThanksGameService.handleAction(roomId, request);
    }
}
