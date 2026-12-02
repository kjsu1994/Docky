package community.game.video.controller;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.video.dto.VideoGameSignalDto;
import community.game.video.service.VideoGameSignalService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

import javax.validation.Valid;
import javax.validation.constraints.Positive;
import java.security.Principal;

@Controller
@RequiredArgsConstructor
@Validated
public class VideoGameSignalWsController {
    private final VideoGameSignalService videoGameSignalService;

    @MessageMapping("/game/video/{gameCode}/room/{roomId}/signal")
    public void relaySignal(@DestinationVariable String gameCode,
                            @Positive @DestinationVariable Long roomId,
                            @Valid VideoGameSignalDto.Request request,
                            Principal principal) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }
        videoGameSignalService.relay(gameCode, roomId, request, principal.getName());
    }
}
