package community.game;

import community.exception.ExceptionController;
import community.game.lasvegas.controller.LasVegasRoomController;
import community.game.lasvegas.service.LasVegasGameService;
import community.game.nothanks.controller.NoThanksRoomController;
import community.game.nothanks.service.NoThanksGameService;
import community.game.tabletop.controller.TabletopGameRoomController;
import community.game.tabletop.service.TabletopGameRoomService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GameRoomControllerValidationTest {

    @Test
    void lasVegasRejectsNonPositiveRoomIdBeforeServiceCall() throws Exception {
        LasVegasGameService service = mock(LasVegasGameService.class);
        MockMvc mockMvc = mockMvc(new LasVegasRoomController(service), "lasVegasRoomController");

        mockMvc.perform(get("/game/las-vegas/rooms/0/state"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void lasVegasCreateRejectsOverlongTitleBeforeServiceCall() throws Exception {
        LasVegasGameService service = mock(LasVegasGameService.class);
        MockMvc mockMvc = mockMvc(new LasVegasRoomController(service), "lasVegasRoomController");

        mockMvc.perform(post("/game/las-vegas/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + "a".repeat(121) + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void noThanksRejectsNonPositiveRoomIdBeforeServiceCall() throws Exception {
        NoThanksGameService service = mock(NoThanksGameService.class);
        MockMvc mockMvc = mockMvc(new NoThanksRoomController(service), "noThanksRoomController");

        mockMvc.perform(get("/game/no-thanks/rooms/0/state"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void noThanksSettingsRejectsOutOfRangeTurnTimeBeforeServiceCall() throws Exception {
        NoThanksGameService service = mock(NoThanksGameService.class);
        MockMvc mockMvc = mockMvc(new NoThanksRoomController(service), "noThanksRoomController");

        mockMvc.perform(patch("/game/no-thanks/rooms/1/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"turnTimeSeconds\":180}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void tabletopRejectsNonPositiveRoomIdBeforeServiceCall() throws Exception {
        TabletopGameRoomService service = mock(TabletopGameRoomService.class);
        MockMvc mockMvc = mockMvc(new TabletopGameRoomController(service), "tabletopGameRoomController");

        mockMvc.perform(get("/game/catan/rooms/0/state"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void tabletopActionRejectsOverlargeTelestrationsImageBeforeServiceCall() throws Exception {
        TabletopGameRoomService service = mock(TabletopGameRoomService.class);
        MockMvc mockMvc = mockMvc(new TabletopGameRoomController(service), "tabletopGameRoomController");

        mockMvc.perform(post("/game/telestrations/rooms/1/actions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"SUBMIT_DRAWING\",\"imageData\":\"" + "a".repeat(160_001) + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    private MockMvc mockMvc(Object controller, String beanName) {
        LocalValidatorFactoryBean validator = validator();
        return MockMvcBuilders
                .standaloneSetup(methodValidatedController(controller, beanName, validator))
                .setValidator(validator)
                .setControllerAdvice(new ExceptionController())
                .build();
    }

    private LocalValidatorFactoryBean validator() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        return validator;
    }

    private Object methodValidatedController(Object controller, String beanName, LocalValidatorFactoryBean validator) {
        MethodValidationPostProcessor processor = new MethodValidationPostProcessor();
        processor.setValidator(validator);
        processor.setProxyTargetClass(true);
        processor.afterPropertiesSet();
        return processor.postProcessAfterInitialization(controller, beanName);
    }
}
