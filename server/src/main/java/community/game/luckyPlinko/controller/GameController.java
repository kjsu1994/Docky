package community.game.luckyPlinko.controller;

import community.game.luckyPlinko.service.DicePlinkoService;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/game")
@RequiredArgsConstructor
public class GameController {

    private final DicePlinkoService dicePlinkoService;
    private final MemberService memberService;

    /**
     * 1단계: 주사위 굴리기 (최초)
     */
    @PostMapping("/dice/roll")
    public ResponseEntity rollDice() {
        Member loginMember = memberService.loginMemberFindByToken();
        DicePlinkoService.DiceResult result = dicePlinkoService.rollDice(loginMember.getMemberId());
        return new ResponseEntity<>(result, HttpStatus.OK);
    }

    /**
     * 1.5단계: 주사위 재굴림 (선택)
     * @param keepIndices 유지할 주사위 인덱스 리스트 (예: [0, 2])
     */
    @PostMapping("/dice/reroll")
    public ResponseEntity rerollDice(@RequestBody List<Integer> keepIndices) {
        Member loginMember = memberService.loginMemberFindByToken();
        DicePlinkoService.DiceResult result = dicePlinkoService.rerollDice(loginMember.getMemberId(), keepIndices);
        return new ResponseEntity<>(result, HttpStatus.OK);
    }

    /**
     * 2단계: 플링코 실행
     */
    @PostMapping("/plinko/play")
    public ResponseEntity playPlinko() {
        Member loginMember = memberService.loginMemberFindByToken();
        DicePlinkoService.PlinkoResult result = dicePlinkoService.playPlinko(loginMember.getMemberId());
        return new ResponseEntity<>(result, HttpStatus.OK);
    }
}
