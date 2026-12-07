package dev.astesio.hotelbooking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

class OpenApiIT extends IntegrationTest {

  @Autowired MockMvc mvc;

  @Test
  void documentsTheEndpoints() throws Exception {
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/bookings'].post.responses['422']").exists())
        .andExpect(jsonPath("$.paths['/bookings/{id}/confirm'].post").exists())
        .andExpect(jsonPath("$.paths['/hotels/{hotelId}/availability'].get").exists());
  }
}
