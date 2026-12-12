package dev.busato.lupus.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MapSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Title, version, auth scheme and the extra spec parts (logout, ProblemDetail errors, required
 * fields) of the generated OpenAPI spec (springdoc reads this bean and the customizers).
 */
@Configuration
public class OpenApiConfig {

  private static final String PROBLEM = "ProblemDetail";
  private static final String DTO_PACKAGE = "dev.busato.lupus.dto.";

  @Bean
  public OpenAPI lupusOpenApi() {
    return new OpenAPI()
        .info(new Info()
            .title("Lupus in Fabula API")
            .version("remake")
            .description("Session cookie auth + CSRF (XSRF-TOKEN cookie -> X-XSRF-TOKEN header). "
                + "Errors are RFC 9457 ProblemDetail. See docs/frontend-guide.md."))
        .components(new Components()
            .addSecuritySchemes("cookieAuth", new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.COOKIE)
                .name("JSESSIONID")))
        // POST /logout is handled by Spring Security's LogoutFilter, so springdoc does not see it
        .paths(new Paths().addPathItem("/logout", new PathItem().post(new Operation()
            .tags(List.of("auth"))
            .summary("Logout: ends the session and removes the remember-me cookie")
            .responses(new ApiResponses()
                .addApiResponse("204", new ApiResponse().description("Logged out"))))));
  }

  /**
   * Every operation can answer with a ProblemDetail (the RFC 9457 body of every error). The schema is
   * added here, not in the OpenAPI bean: springdoc drops the components of the bean it merges.
   */
  @Bean
  public OpenApiCustomizer problemDetailErrors() {
    return openApi -> {
      openApi.getComponents().addSchemas(PROBLEM, problemDetailSchema());
      openApi.getPaths().values().forEach(path -> path.readOperations().forEach(op ->
          op.getResponses().addApiResponse("default", new ApiResponse()
              .description("Error (RFC 9457 ProblemDetail)")
              .content(new Content().addMediaType("application/json", new MediaType()
                  .schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM)))))));
    };
  }

  /**
   * The fields of every *Response record are always in the JSON, so they are required, except the
   * ones a @JsonInclude may leave out (NON_NULL / NON_EMPTY): those are optional.
   */
  @Bean
  public OpenApiCustomizer requiredResponseFields() {
    return openApi -> {
      if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) return;
      openApi.getComponents().getSchemas().forEach((name, schema) -> {
        if (!name.endsWith("Response") || schema.getProperties() == null) return;
        List<String> required = new ArrayList<>();
        for (Object property : schema.getProperties().keySet()) {
          String field = property.toString();
          if (!omittedByJson(name, field)) required.add(field);
        }
        schema.setRequired(required);
      });
    };
  }

  /** True when the DTO field carries a @JsonInclude that can leave it out of the JSON. */
  private static boolean omittedByJson(String schemaName, String property) {
    try {
      Field field = Class.forName(DTO_PACKAGE + schemaName).getDeclaredField(property);
      JsonInclude include = field.getAnnotation(JsonInclude.class);
      return include != null && (include.value() == JsonInclude.Include.NON_NULL
          || include.value() == JsonInclude.Include.NON_EMPTY);
    } catch (ReflectiveOperationException e) {
      return false; // not a DTO record with that field: keep it required
    }
  }

  /** The body of every error: the standard ProblemDetail members, plus "errors" for validation (400). */
  private static ObjectSchema problemDetailSchema() {
    ObjectSchema schema = new ObjectSchema();
    schema.addProperty("type", new StringSchema().format("uri").description("Problem type URI"));
    schema.addProperty("title", new StringSchema().description("Short summary of the problem"));
    schema.addProperty("status", new IntegerSchema().description("HTTP status code"));
    schema.addProperty("detail", new StringSchema().description("Explanation of this occurrence"));
    schema.addProperty("instance", new StringSchema().format("uri").description("URI of this occurrence"));
    schema.addProperty("errors", new MapSchema()
        .additionalProperties(new StringSchema())
        .description("Validation errors only (400): field name -> message"));
    schema.setRequired(List.of("type", "title", "status"));
    return schema;
  }
}
