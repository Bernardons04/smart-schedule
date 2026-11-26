package com.smartschedule.backend.common.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartschedule.backend.common.config.TimeConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @RestController
    @RequestMapping("/test/exceptions")
    static class SampleController {

        @GetMapping("/not-found")
        public void throwNotFound() {
            throw new ResourceNotFoundException("Entity not found with given id");
        }

        @GetMapping("/business-rule")
        public void throwBusinessRule() {
            throw new BusinessRuleException("Slot is already occupied");
        }
    }

    @BeforeEach
    void setUp() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(new TimeConfig().clock());
        mockMvc = MockMvcBuilders.standaloneSetup(new SampleController())
            .setControllerAdvice(handler)
            .build();
    }

    @Test
    void shouldHandleResourceNotFoundExceptionAs404() throws Exception {
        mockMvc.perform(get("/test/exceptions/not-found"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.title").value("Resource Not Found"))
            .andExpect(jsonPath("$.detail").value("Entity not found with given id"))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void shouldHandleBusinessRuleExceptionAs422() throws Exception {
        mockMvc.perform(get("/test/exceptions/business-rule"))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.title").value("Business Rule Violation"))
            .andExpect(jsonPath("$.detail").value("Slot is already occupied"))
            .andExpect(jsonPath("$.status").value(422))
            .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }
}
