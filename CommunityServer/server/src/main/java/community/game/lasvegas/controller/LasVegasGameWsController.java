package community.game.lasvegas.controller;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.lasvegas.dto.LasVegasGameWsDto;
import community.game.lasvegas.service.LasVegasGameService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
@RequiredArgsConstructor
public class LasVegasGameWsController {
    private final LasVegasGameService lasVegasGameService;

    @MessageMapping("/game/las-vegas/{roomId}/action")
    public void handleAction(@DestinationVariable Long roomId,
                             LasVegasGameWsDto.ActionRequest request,
                             Principal principal) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }
        lasVegasGameService.handleAction(roomId, request, principal.getName());
    }
}
