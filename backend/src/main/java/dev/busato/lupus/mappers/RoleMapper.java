package dev.busato.lupus.mappers;

import dev.busato.lupus.dto.RoleResponse;
import dev.busato.lupus.model.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RoleMapper {

  private final Descriptions descriptions;

  public RoleResponse mapToResponse(Role role) {
    return new RoleResponse(
        role,
        role.getType(),
        role.getWithWhoWins(),
        role.getMaxNumber(),
        role.getMinNumber(),
        descriptions.of("role." + role.name() + ".shortDescription", role.getShortDescription()),
        descriptions.of("role." + role.name() + ".description", role.getDescription()));
  }
}
