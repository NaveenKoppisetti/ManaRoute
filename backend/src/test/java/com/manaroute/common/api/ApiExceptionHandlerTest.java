package com.manaroute.common.api;

import java.sql.SQLException;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiExceptionHandlerTest {

    private RuntimeException controllerFailure = new IllegalStateException("fixture-only-exception-detail");

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void invalidBodyReturnsASafeValidationProblem() throws Exception {
        mvc.perform(post("/test-only/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:manaroute:problem:validation-failed"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.instance").isNotEmpty())
                .andExpect(content().string(not(containsString("fixture-only-validation-detail"))));
    }

    @Test
    void unexpectedFailureOmitsTheInternalMessageAndStackTrace() throws Exception {
        mvc.perform(get("/test-only/fail"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(content().string(not(containsString("fixture-only-exception-detail"))))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void wrappedDatabaseConnectionFailureReturnsSanitizedUnavailableProblem() throws Exception {
        for (String sqlState : List.of("08006", "57P01", "53300")) {
            databaseProblem(new TransactionSystemException("fixture-only jdbc:postgresql://fixture.invalid",
                    new SQLException("fixture-only SELECT private_columns FROM test_fixture", sqlState)),
                    503, "TEMPORARILY_UNAVAILABLE");
        }
    }

    @Test
    void lockAndSerializationFailuresKeepTheRetryableTransactionProblem() throws Exception {
        for (String sqlState : List.of("55P03", "40P01", "40001")) {
            databaseProblem(new TransactionSystemException("fixture-only transaction conflict",
                    new SQLException("fixture-only lock or serialization failure", sqlState)),
                    503, "RETRYABLE_TRANSACTION");
        }
    }

    @Test
    void unrelatedPersistenceAndTransactionFailuresRemainInternalErrors() throws Exception {
        databaseProblem(new TransactionSystemException("fixture-only transaction failure",
                new SQLException("fixture-only invalid statement", "42601")), 500, "INTERNAL_ERROR");
        databaseProblem(new DataIntegrityViolationException("fixture-only rejected row"),
                500, "INTERNAL_ERROR");
    }

    private ResultActions databaseProblem(RuntimeException failure, int statusCode, String code) throws Exception {
        controllerFailure = failure;
        return mvc.perform(get("/test-only/fail"))
                .andExpect(status().is(statusCode))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(content().string(not(containsString("fixture-only"))));
    }

    @RestController
    class TestController {

        @PostMapping("/test-only/validate")
        void validate(@Valid @RequestBody Input input) {
        }

        @GetMapping("/test-only/fail")
        void fail() {
            throw controllerFailure;
        }
    }

    record Input(@NotBlank(message = "fixture-only-validation-detail") String name) {
    }
}
