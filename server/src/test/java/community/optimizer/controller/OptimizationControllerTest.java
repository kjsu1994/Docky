package community.optimizer.controller;

import community.exception.ExceptionController;
import community.facility.optimizer.controller.OptimizationController;
import community.facility.optimizer.service.OptimizationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OptimizationControllerTest {

    @Test
    @DisplayName("optimize should return standard error response when address count is insufficient")
    void optimizeReturnsStandardErrorWhenAddressCountIsInsufficient() throws Exception {
        OptimizationService optimizationService = mock(OptimizationService.class);
        MockMvc mockMvc = mockMvc(optimizationService);

        mockMvc.perform(post("/optimizer/optimize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[\"서울특별시 강남구 테헤란로 521\"]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"))
                .andExpect(jsonPath("$.message").value("주소는 최소 2개 이상 입력해주세요."));

        verifyNoInteractions(optimizationService);
    }

    @Test
    @DisplayName("legacy api-prefixed optimizer path remains compatible")
    void apiPrefixedOptimizerPathStillWorks() throws Exception {
        OptimizationService optimizationService = mock(OptimizationService.class);
        MockMvc mockMvc = mockMvc(optimizationService);

        mockMvc.perform(post("/api/optimizer/optimize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[\"서울특별시 강남구 테헤란로 521\"]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));

        verifyNoInteractions(optimizationService);
    }

    @Test
    @DisplayName("optimize should reject more than 8 addresses before service call")
    void optimizeRejectsTooManyAddressesBeforeServiceCall() throws Exception {
        OptimizationService optimizationService = mock(OptimizationService.class);
        MockMvc mockMvc = mockMvc(optimizationService);

        mockMvc.perform(post("/optimizer/optimize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[\"A\",\"B\",\"C\",\"D\",\"E\",\"F\",\"G\",\"H\",\"I\"]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"))
                .andExpect(jsonPath("$.message").value("주소는 최대 8개까지 입력할 수 있습니다."));

        verifyNoInteractions(optimizationService);
    }

    private MockMvc mockMvc(OptimizationService optimizationService) {
        return MockMvcBuilders
                .standaloneSetup(new OptimizationController(optimizationService))
                .setControllerAdvice(new ExceptionController())
                .build();
    }
}
