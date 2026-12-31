package br.com.architecthero.scheduling.infrastructure.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test-no-security")
class NoSecurityProfileIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void allowsLocalRequestsWithoutJwt() throws Exception {
        mockMvc.perform(get("/api/v1/units"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/units")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Unidade Perfil Local",
                                  "contactEmail": "local@architecthero.dev",
                                  "phone": "1133334444",
                                  "address": {
                                    "street": "Rua Local",
                                    "number": "10",
                                    "neighborhood": "Centro",
                                    "city": "Sao Paulo",
                                    "state": "SP",
                                    "zipCode": "01001000"
                                  }
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/units")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "contactEmail": "invalid",
                                  "phone": "",
                                  "address": {
                                    "street": "",
                                    "number": "",
                                    "neighborhood": "Centro",
                                    "city": "Sao Paulo",
                                    "state": "XX",
                                    "zipCode": "invalid"
                                  }
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_VALIDATION_ERROR"));
    }
}
