package dev.busato.lupus.engine;

import dev.busato.lupus.engine.roles.BerserkerBehavior;
import dev.busato.lupus.engine.roles.DorkyBehavior;
import dev.busato.lupus.engine.roles.ExplorerBehavior;
import dev.busato.lupus.engine.roles.FerrymanBehavior;
import dev.busato.lupus.engine.roles.ForgerBehavior;
import dev.busato.lupus.engine.roles.GamblerBehavior;
import dev.busato.lupus.engine.roles.HarlotBehavior;
import dev.busato.lupus.engine.roles.IllusionistBehavior;
import dev.busato.lupus.engine.roles.InnkeeperBehavior;
import dev.busato.lupus.engine.roles.KnightBehavior;
import dev.busato.lupus.engine.roles.MediumBehavior;
import dev.busato.lupus.engine.roles.NoNightPower;
import dev.busato.lupus.engine.roles.PackBehavior;
import dev.busato.lupus.engine.roles.PiperBehavior;
import dev.busato.lupus.engine.roles.PlagueBehavior;
import dev.busato.lupus.engine.roles.PuppyBehavior;
import dev.busato.lupus.engine.roles.SeerBehavior;
import dev.busato.lupus.engine.roles.SheriffBehavior;
import dev.busato.lupus.engine.roles.TrackerBehavior;
import dev.busato.lupus.engine.roles.VultureBehavior;
import dev.busato.lupus.engine.roles.WatchmanBehavior;
import dev.busato.lupus.model.Role;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** The behaviour of every role; roles without a night power get one that sends nothing. */
public final class Roles {

  private static final Map<Role, RoleBehavior> BEHAVIORS;

  static {
    EnumMap<Role, RoleBehavior> map = new EnumMap<>(Role.class);
    RoleBehavior none = new NoNightPower();
    for (Role role : Role.values()) {
      map.put(role, none);
    }
    map.put(Role.WOLF, new PackBehavior());
    map.put(Role.BERSERKER, new BerserkerBehavior());
    map.put(Role.EXPLORER, new ExplorerBehavior());
    map.put(Role.PUPPY, new PuppyBehavior());
    map.put(Role.DORKY, new DorkyBehavior());
    map.put(Role.SEER, new SeerBehavior());
    map.put(Role.KNIGHT, new KnightBehavior());
    map.put(Role.MEDIUM, new MediumBehavior());
    map.put(Role.SHERIFF, new SheriffBehavior());
    map.put(Role.ILLUSIONIST, new IllusionistBehavior());
    map.put(Role.PLAGUE_SPREADER, new PlagueBehavior());
    map.put(Role.WATCHMAN, new WatchmanBehavior());
    map.put(Role.TRACKER, new TrackerBehavior());
    map.put(Role.HARLOT, new HarlotBehavior());
    map.put(Role.WOLF_BOMBER, new PackBehavior());
    map.put(Role.FERRYMAN, new FerrymanBehavior());
    map.put(Role.INNKEEPER, new InnkeeperBehavior());
    map.put(Role.FORGER, new ForgerBehavior());
    map.put(Role.VULTURE, new VultureBehavior());
    map.put(Role.PIPER, new PiperBehavior());
    map.put(Role.GAMBLER, new GamblerBehavior());
    BEHAVIORS = Collections.unmodifiableMap(map);
  }

  private Roles() {}

  public static RoleBehavior of(Role role) {
    return BEHAVIORS.get(role);
  }
}
