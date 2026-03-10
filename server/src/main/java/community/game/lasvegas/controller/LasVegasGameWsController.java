package community.game.lasvegas.controller;

import community.game.lasvegas.dto.LasVegasGameWsDto;
import community.game.lasvegas.service.LasVegasGameService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class LasVegasGameWsController {
    private final LasVegasGameService lasVegasGameService;

    @MessageMapping("/game/las-vegas/{roomId}/action")
    public void handleAction(@DestinationVariable Long roomId, LasVegasGameWsDto.ActionRequest request) {
        lasVegasGameService.handleAction(roomId, request);
    }
}
