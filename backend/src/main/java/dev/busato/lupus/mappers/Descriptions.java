package dev.busato.lupus.mappers;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/** The descriptions of roles and settings in every supported language, keyed by language code ("en", "it"). */
@Component
@RequiredArgsConstructor
public class Descriptions {

  /** To add a language: add messages_xx.properties and its Locale here. */
  static final List<Locale> LANGUAGES = List.of(Locale.ENGLISH, Locale.ITALIAN);

  private final MessageSource messageSource;

  /** "en" is the text of the enum; the other languages come from the bundles (the enum text if the key is missing). */
  public Map<String, String> of(String key, String english) {
    Map<String, String> texts = new LinkedHashMap<>();
    texts.put("en", english);
    for (Locale locale : LANGUAGES) {
      if (!locale.equals(Locale.ENGLISH)) {
        texts.put(locale.getLanguage(), messageSource.getMessage(key, null, english, locale));
      }
    }
    return texts;
  }
}
