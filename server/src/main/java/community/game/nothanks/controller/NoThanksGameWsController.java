package community.game.nothanks.controller;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.nothanks.dto.NoThanksGameWsDto;
import community.game.nothanks.service.NoThanksGameService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
@RequiredArgsConstructor
public class NoThanksGameWsController {
    private final NoThanksGameService noThanksGameService;

    @MessageMapping("/game/no-thanks/{roomId}/action")
    public void handleAction(@DestinationVariable Long roomId,
                             NoThanksGameWsDto.ActionRequest request,
                             Principal principal) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }
        noThanksGameService.handleAction(roomId, request, principal.getName());
    }
}
