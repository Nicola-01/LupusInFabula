package dev.busato.lupus.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/** Every description comes in all languages: "en" is the enum text, "it" comes from messages_it.properties. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RoleDescriptionLocaleTest {

  private static final String WOLF_FILTER = "$.roles.EVIL[?(@.name=='WOLF')]";
  private static final String MASTER_FREE_FILTER = "$[?(@.name=='MASTER_FREE')].description";

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;

  /** The Italian text as written in the bundle file (not through the code under test). */
  private static String italian(String key) throws IOException {
    Properties bundle = new Properties();
    try (Reader reader =
        new InputStreamReader(
            new ClassPathResource("messages_it.properties").getInputStream(),
            StandardCharsets.UTF_8)) {
      bundle.load(reader);
    }
    return bundle.getProperty(key);
  }

  /** GET /game/settings needs a login: signs up a user and returns its session. */
  private MockHttpSession login() throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/signup")
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"username\": \"locale-user\", \"email\": \"locale@test.it\", \"password\": \"Passw0rd!\"}"))
            .andExpect(status().isCreated())
            .andReturn();
    return (MockHttpSession) result.getRequest().getSession(false);
  }

  @Test
  void rolesCarryEnglishAndItalianDescriptions() throws Exception {
    mockMvc
        .perform(get("/api/rules/roles"))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath(WOLF_FILTER + ".shortDescription.en")
                .value(hasItem(Role.WOLF.getShortDescription())))
        .andExpect(
            jsonPath(WOLF_FILTER + ".shortDescription.it")
                .value(hasItem(italian("role.WOLF.shortDescription"))))
        .andExpect(
            jsonPath(WOLF_FILTER + ".description.en").value(hasItem(Role.WOLF.getDescription())))
        .andExpect(
            jsonPath(WOLF_FILTER + ".description.it")
                .value(hasItem(italian("role.WOLF.description"))));
  }

  /** Every role has both texts in both languages; the full Italian text is not the short one. */
  @Test
  void everyRoleHasShortAndFullTexts() throws Exception {
    MvcResult result =
        mockMvc.perform(get("/api/rules/roles")).andExpect(status().isOk()).andReturn();
    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    JsonNode byType = body.get("roles");
    int count = 0;
    for (JsonNode type : byType) {
      for (JsonNode role : type) {
        String name = role.get("name").asText();
        JsonNode shortText = role.get("shortDescription");
        JsonNode fullText = role.get("description");
        assertTrue(shortText.hasNonNull("en") && shortText.hasNonNull("it"), name);
        assertTrue(fullText.hasNonNull("en") && fullText.hasNonNull("it"), name);
        assertTrue(shortText.get("en").asText().length() <= 130, name);
        assertNotEquals(shortText.get("it").asText(), fullText.get("it").asText(), name);
        count++;
      }
    }
    assertEquals(Role.values().length, count);
  }

  @Test
  void settingsCarryEnglishAndItalianDescriptions() throws Exception {
    mockMvc
        .perform(get("/game/settings").session(login()))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath(MASTER_FREE_FILTER + ".en")
                .value(hasItem(GameSetting.MASTER_FREE.getDescription())))
        .andExpect(
            jsonPath(MASTER_FREE_FILTER + ".it")
                .value(hasItem(italian("setting.MASTER_FREE.description"))));
  }
}
