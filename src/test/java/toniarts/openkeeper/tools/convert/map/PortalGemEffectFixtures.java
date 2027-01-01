package toniarts.openkeeper.tools.convert.map;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.utils.Color;

/** Synthetic definitions and texture for carrier-effect regression tests. */
public final class PortalGemEffectFixtures {
    private PortalGemEffectFixtures() {
    }

    public static IKwdFile level(EffectElement.EffectElementFlag... flags) {
        Effect effect = effect("Gem dust sparkles");

        // The charge up starts 290 to 310 above its point, as in the data
        Effect chargeUp = effect("Charge up Effect spiral");
        chargeUp.setLowerHeightLimit(290);
        chargeUp.setUpperHeightLimit(310);

        // The fire and frost charge ups have elements that move, as in the data
        Effect fire = effect("Fire Flame Effect");
        fire.setGenerateIds(List.of(445));
        Effect frost = effect("Frost Ball");
        frost.setGenerateIds(List.of(445));
        // The Horned Reaper's feet (268, 282, 292) are made the same way too
        Map<Integer, Effect> effects = Map.of(257, effect, 262, effect, 211, chargeUp, 88, fire, 27, frost,
                135, effect("Vampire Drain Charge."), 283, effect("Lightning charge up effect"), 268, effect, 282, effect, 292, effect);
        ArtResource art = new ArtResource();
        art.setName("TestGemTexture");
        art.setType(ArtResource.ArtResourceType.ADDITIVE_ALPHA);
        art.setFlags(EnumSet.noneOf(ArtResource.ArtResourceFlag.class));
        art.setData(ArtResource.KEY_FRAMES, 16);
        art.setData(ArtResource.KEY_WIDTH, 1);
        EffectElement element = new EffectElement();
        EffectElement rising = new EffectElement();
        rising.setMinSpeedYz(1);
        rising.setMaxSpeedYz(1);
        for (EffectElement each : List.of(element, rising)) {
            each.setName("Gem dust sparkle element");
            each.setArtResource(art);
            each.setFlags(EnumSet.of(EffectElement.EffectElementFlag.FADE, flags));
            each.setColor(new Color(180, 180, 250));
            each.setMinHp(40);
            each.setMaxHp(40);
            each.setMinScale(0.1f);
            each.setMaxScale(0.15f);
            each.setScaleRatio(0.5f);
        }

        // The Horned Reaper's eye glow (241) is made the same way, under its own name so a test can tell its emitter apart
        Effect eyeGlow = effect("Horney Eye Glow Effect");
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    // The fire on a burning creature (262) is made the same way
                    case "getEffect" -> (int) args[0] == 241 ? eyeGlow : effects.get((int) args[0]);

                    // The spells cast the shots they have in the data: 1 Warlock Fireball, 3 Mistress Freeze,
                    // 4 Mistress Lightning, 10 Drain and 13 Haste Creature
                    case "getCreatureSpellById" -> {
                        CreatureSpell spell = new CreatureSpell();
                        spell.setShotTypeId(switch ((short) args[0]) {
                            case 1 -> (short) 1;
                            case 3 -> (short) 8;
                            case 4 -> (short) 30;
                            case 10 -> (short) 42;
                            default -> (short) 6;
                        });
                        yield spell;
                    }
                    case "getEffectElement" -> switch ((int) args[0]) {
                        case 444 -> element;
                        case 445 -> rising;
                        default -> null;
                    };
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static Effect effect(String name) {
        Effect effect = new Effect();
        effect.setName(name);
        effect.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        effect.setGenerateIds(List.of(444));
        effect.setMinHp(2);
        effect.setMaxHp(2);
        effect.setElementsPerTurn((short) 2);
        effect.setGenerationType(Effect.GenerationType.CUBE_GEN);
        return effect;
    }

    public static DesktopAssetManager assets() {
        return new DesktopAssetManager(true) {
            @Override
            public Texture loadTexture(TextureKey key) {
                return new Texture2D(new Image(Image.Format.RGBA8, 1, 1,
                        BufferUtils.createByteBuffer(new byte[]{-1, -1, -1, -1}), ColorSpace.Linear));
            }
        };
    }

    public static Creature creature(Creature.CreatureFlag... flags) {
        Creature creature = new Creature();
        creature.setFlags(flags.length == 0 ? EnumSet.noneOf(Creature.CreatureFlag.class) : EnumSet.copyOf(List.of(flags)));
        return creature;
    }
}
