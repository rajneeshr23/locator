package com.locator.common.web;

import com.locator.common.error.GlobalExceptionHandler;
import com.locator.common.error.LocatorException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CorrelationIdFilterAndExceptionHandlerTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new CorrelationIdFilter())
            .build();

    @AfterEach
    void tearDown() {
        CorrelationIdHolder.clear();
    }

    @Test
    void preservesIncomingCorrelationIdAndCleansUpMdc() throws Exception {
        String incoming = UUID.randomUUID().toString();

        mockMvc.perform(get("/test/not-found")
                        .header(CorrelationIdConstants.HEADER_NAME, incoming))
                .andExpect(status().isNotFound())
                .andExpect(header().string(CorrelationIdConstants.HEADER_NAME, incoming))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.errorCode").value("DESTINATION_NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").value(incoming))
                .andExpect(jsonPath("$.path").value("/test/not-found"));

        assertThat(CorrelationIdHolder.get()).isEmpty();
    }

    @Test
    void generatesUuidCorrelationIdWhenHeaderMissing() throws Exception {
        var result = mockMvc.perform(get("/test/ok"))
                .andExpect(status().isOk())
                .andExpect(header().exists(CorrelationIdConstants.HEADER_NAME))
                .andReturn();

        String generated = result.getResponse().getHeader(CorrelationIdConstants.HEADER_NAME);
        assertThat(UUID.fromString(generated)).isNotNull();
        assertThat(CorrelationIdHolder.get()).isEmpty();
    }

    @Test
    void formatsValidationErrorsInStandardErrorResponse() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
    }

    @RestController
    static class TestController {
        @GetMapping("/test/ok")
        String ok() {
            return "ok";
        }

        @GetMapping("/test/not-found")
        String notFound() {
            throw LocatorException.notFound("DESTINATION_NOT_FOUND", "Destination does not exist");
        }

        @PostMapping("/test/validate")
        String validate(@Valid @RequestBody SampleBody body) {
            return body.name();
        }
    }

    record SampleBody(@NotBlank String name) {
    }
}
