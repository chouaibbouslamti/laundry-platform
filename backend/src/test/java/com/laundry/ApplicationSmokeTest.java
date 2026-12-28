package com.laundry;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Boots the whole Spring context and calls the one endpoint that exists in this step: the Actuator
 * health probe. Since Step 4 the health indicator includes the database, so this test also proves
 * that the datasource connects and the Flyway migrations are applied before the app reports UP.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApplicationSmokeTest extends PostgresTestSupport {

  @Autowired private MockMvc mockMvc;

  @Test
  void healthEndpointIsUp() throws Exception {
    mockMvc
        .perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }
}
