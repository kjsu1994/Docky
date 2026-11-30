package community.game.resume;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/game/resume")
public class GameResumeController {
    private final GameResumeService gameResumeService;

    @GetMapping
    public ResponseEntity<GameResumeDto.ResumeResponse> getMyResumeRooms() {
        return ResponseEntity.ok(gameResumeService.getMyResumeRooms());
    }
}
