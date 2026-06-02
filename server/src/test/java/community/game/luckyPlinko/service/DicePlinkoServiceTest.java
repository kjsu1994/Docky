package community.game.luckyPlinko.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DicePlinkoServiceTest {

    private static final Long MEMBER_ID = 7L;
    private static final String DICE_KEY = "game:dice:values:" + MEMBER_ID;
    private static final String MARBLE_KEY = "game:marbles:" + MEMBER_ID;
    private static final String LOCK_KEY = "game:lock:" + MEMBER_ID;

    @Test
    void rollDiceDeductsEntryCostAndClearsStaleMarbleState() {
        TestContext context = context();
        Member member = new Member();
        member.setPoint(150);
        when(context.memberService.findVerifiedMemberForUpdate(MEMBER_ID)).thenReturn(member);
        allowGameLock(context);

        DicePlinkoService.DiceResult result = context.service.rollDice(MEMBER_ID);

        assertThat(member.getPoint()).isEqualTo(50);
        assertThat(result.getTotalPoint()).isEqualTo(50);
        assertThat(result.getDice()).hasSize(5);
        assertThat(result.getDice()).allSatisfy(value -> assertThat(value).isBetween(1, 6));
        assertThat(result.isCanReroll()).isTrue();
        verify(context.redisTemplate).delete(MARBLE_KEY);
        verify(context.valueOperations).set(eq(DICE_KEY), eq(result.getDice()), eq(5L), eq(TimeUnit.MINUTES));
    }

    @Test
    void rollDiceRejectsInsufficientPointsBeforeOpeningState() {
        TestContext context = context();
        Member member = new Member();
        member.setPoint(99);
        when(context.memberService.findVerifiedMemberForUpdate(MEMBER_ID)).thenReturn(member);

        BusinessLogicException exception = assertThrows(
                BusinessLogicException.class,
                () -> context.service.rollDice(MEMBER_ID)
        );

        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
        assertThat(exception.getMessage()).contains("100포인트");
        assertThat(member.getPoint()).isEqualTo(99);
        verifyNoInteractions(context.valueOperations);
    }

    @Test
    void rerollRejectsDuplicateKeepIndices() {
        TestContext context = context();

        BusinessLogicException exception = assertThrows(
                BusinessLogicException.class,
                () -> context.service.rerollDice(MEMBER_ID, List.of(0, 0))
        );

        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
    }

    @Test
    void rerollRejectsOutOfRangeOrNullKeepIndices() {
        TestContext context = context();

        BusinessLogicException outOfRange = assertThrows(
                BusinessLogicException.class,
                () -> context.service.rerollDice(MEMBER_ID, List.of(0, 5))
        );
        BusinessLogicException nullIndex = assertThrows(
                BusinessLogicException.class,
                () -> context.service.rerollDice(MEMBER_ID, Arrays.asList(0, null))
        );

        assertThat(outOfRange.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
        assertThat(nullIndex.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
    }

    @Test
    void rerollWithoutActiveDiceUsesBusinessError() {
        TestContext context = context();
        allowGameLock(context);
        when(context.valueOperations.get(DICE_KEY)).thenReturn(null);

        BusinessLogicException exception = assertThrows(
                BusinessLogicException.class,
                () -> context.service.rerollDice(MEMBER_ID, List.of(0, 2))
        );

        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
        assertThat(exception.getMessage()).contains("주사위를 먼저 굴려주세요");
    }

    @Test
    void rerollRejectsCorruptStoredDiceState() {
        TestContext context = context();
        allowGameLock(context);
        when(context.valueOperations.get(DICE_KEY)).thenReturn(List.of(1, 2, 3, 4, 9));

        BusinessLogicException exception = assertThrows(
                BusinessLogicException.class,
                () -> context.service.rerollDice(MEMBER_ID, List.of(0, 2))
        );

        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
    }

    @Test
    void rerollKeepsSelectedDiceAndClearsOneShotState() {
        TestContext context = context();
        allowGameLock(context);
        when(context.valueOperations.get(DICE_KEY)).thenReturn(List.of(1, 2, 3, 4, 5));

        DicePlinkoService.DiceResult result = context.service.rerollDice(MEMBER_ID, List.of(0, 2, 4));

        assertThat(result.isCanReroll()).isFalse();
        assertThat(result.getDice()).hasSize(5);
        assertThat(result.getDice().get(0)).isEqualTo(1);
        assertThat(result.getDice().get(2)).isEqualTo(3);
        assertThat(result.getDice().get(4)).isEqualTo(5);
        assertThat(result.getDice()).allSatisfy(value -> assertThat(value).isBetween(1, 6));
        verify(context.valueOperations).set(eq(MARBLE_KEY), any(), eq(5L), eq(TimeUnit.MINUTES));
        verify(context.redisTemplate).delete(DICE_KEY);
    }

    @Test
    void playRejectsOversizedStoredMarbleCountBeforeMemberLookup() {
        TestContext context = context();
        allowGameLock(context);
        when(context.valueOperations.get(MARBLE_KEY)).thenReturn(5000);
        when(context.valueOperations.get(DICE_KEY)).thenReturn(null);

        BusinessLogicException exception = assertThrows(
                BusinessLogicException.class,
                () -> context.service.playPlinko(MEMBER_ID)
        );

        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
        verifyNoInteractions(context.memberService);
    }

    @Test
    void playRejectsCorruptDiceFallbackBeforeMemberLookup() {
        TestContext context = context();
        allowGameLock(context);
        when(context.valueOperations.get(MARBLE_KEY)).thenReturn(null);
        when(context.valueOperations.get(DICE_KEY)).thenReturn(List.of(1, 2, 3, 4));

        BusinessLogicException exception = assertThrows(
                BusinessLogicException.class,
                () -> context.service.playPlinko(MEMBER_ID)
        );

        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
        verifyNoInteractions(context.memberService);
    }

    @Test
    void playUsesValidStoredMarblesAndClearsState() {
        TestContext context = context();
        Member member = new Member();
        member.setPoint(20);
        allowGameLock(context);
        when(context.valueOperations.get(MARBLE_KEY)).thenReturn(1);
        when(context.memberService.findVerifiedMemberForUpdate(MEMBER_ID)).thenReturn(member);

        DicePlinkoService.PlinkoResult result = context.service.playPlinko(MEMBER_ID);

        assertThat(result.getMarblesUsed()).isEqualTo(1);
        assertThat(result.getLandingSlots()).hasSize(1);
        assertThat(result.getLandingSlots().get(0)).isBetween(0, 7);
        assertThat(result.getMultipliers()).hasSize(8);
        assertThat(result.getEarnedPoint()).isIn(1, 5, 10, 30);
        assertThat(result.getTotalPoint()).isEqualTo(20 + result.getEarnedPoint());
        verify(context.redisTemplate).delete(MARBLE_KEY);
        verify(context.redisTemplate).delete(DICE_KEY);
    }

    @Test
    void playRejectsConcurrentActionBeforeMemberLookup() {
        TestContext context = context();
        when(context.valueOperations.setIfAbsent(eq(LOCK_KEY), eq("LOCKED"), eq(10L), eq(TimeUnit.SECONDS))).thenReturn(false);

        BusinessLogicException exception = assertThrows(
                BusinessLogicException.class,
                () -> context.service.playPlinko(MEMBER_ID)
        );

        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
        assertThat(exception.getMessage()).contains("처리하는 중");
        verifyNoInteractions(context.memberService);
    }

    @SuppressWarnings("unchecked")
    private TestContext context() {
        MemberService memberService = mock(MemberService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        return new TestContext(
                new DicePlinkoService(memberService, redisTemplate),
                memberService,
                redisTemplate,
                valueOperations
        );
    }

    private void allowGameLock(TestContext context) {
        when(context.valueOperations.setIfAbsent(eq(LOCK_KEY), eq("LOCKED"), eq(10L), eq(TimeUnit.SECONDS))).thenReturn(true);
    }

    private static class TestContext {
        private final DicePlinkoService service;
        private final MemberService memberService;
        private final RedisTemplate<String, Object> redisTemplate;
        private final ValueOperations<String, Object> valueOperations;

        private TestContext(DicePlinkoService service,
                            MemberService memberService,
                            RedisTemplate<String, Object> redisTemplate,
                            ValueOperations<String, Object> valueOperations) {
            this.service = service;
            this.memberService = memberService;
            this.redisTemplate = redisTemplate;
            this.valueOperations = valueOperations;
        }
    }
}
