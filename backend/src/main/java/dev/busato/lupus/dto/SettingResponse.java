package dev.busato.lupus.dto;

import dev.busato.lupus.model.GameSetting;
import java.util.Map;

public record SettingResponse(GameSetting name, Map<String, String> description) {}
