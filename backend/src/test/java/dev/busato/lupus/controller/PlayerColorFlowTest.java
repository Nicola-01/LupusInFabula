package dev.busato.lupus.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/** PUT /user/me/color and where the color is shown; whole stack, each test rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlayerColorFlowTest {

  private static final String PASSWORD = "Passw0rd!";

  @Autowired private MockMvc mockMvc;

  /** Signs up and returns the session of the new user. */
  private MockHttpSession signup(String username, String email) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/signup")
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\": \"%s\", \"email\": \"%s\", \"password\": \"%s\"}"
                        .formatted(username, email, PASSWORD)))
            .andExpect(status().isCreated())
            .andReturn();
    return (MockHttpSession) result.getRequest().getSession(false);
  }

  private void setColor(MockHttpSession session, String json, int expectedStatus) throws Exception {
    mockMvc
        .perform(put("/user/me/color").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
            .content(json))
        .andExpect(status().is(expectedStatus));
  }

  @Test
  void colorIsSavedInLowerCase_andSeenByOthers() throws Exception {
    MockHttpSession session = signup("wolf-user", "wolf@test.it");
    MockHttpSession other = signup("other-user", "other@test.it");

    setColor(session, "{\"color\": \"#E11D48\"}", 204);

    mockMvc
        .perform(get("/user/me").session(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.color").value("#e11d48"));
    mockMvc
        .perform(get("/user/wolf-user").session(other))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.color").value("#e11d48"));
  }

  @Test
  void colorIsInSession() throws Exception {
    MockHttpSession session = signup("wolf-user", "wolf@test.it");
    setColor(session, "{\"color\": \"#e11d48\"}", 204);

    mockMvc
        .perform(get("/api/session").session(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.color").value("#e11d48"));
  }

  @Test
  void invalidColor_isBadRequest() throws Exception {
    MockHttpSession session = signup("wolf-user", "wolf@test.it");

    setColor(session, "{\"color\": \"red\"}", 400);
  }

  @Test
  void nullColor_resetsToDefault() throws Exception {
    MockHttpSession session = signup("wolf-user", "wolf@test.it");
    setColor(session, "{\"color\": \"#e11d48\"}", 204);

    setColor(session, "{\"color\": null}", 204);

    mockMvc
        .perform(get("/user/me").session(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.color").value(nullValue()));
  }

  @Test
  void setColor_withoutLogin_isUnauthorized() throws Exception {
    mockMvc
        .perform(put("/user/me/color").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"color\": \"#e11d48\"}"))
        .andExpect(status().isUnauthorized());
  }
}
