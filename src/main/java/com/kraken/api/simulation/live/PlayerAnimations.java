package com.kraken.api.simulation.live;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.runelite.api.gameval.AnimationID;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tells the player's attack animations from the ones it plays in between. Every weapon has its own block animation
 * and new ones come with the game's updates, so they are read off RuneLite's names for them
 * ({@code HUMAN_SPEAR_BLOCK}, {@code HUMAN_SHIELD_DEFENCE}, {@code HUMAN_EAT}) instead of a list of ids.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PlayerAnimations {
    /** Words of a name that mark an animation as no attack, whole or at a word's end ({@code UNARMEDBLOCK}). */
    private static final List<String> NOT_AN_ATTACK = Arrays.asList("BLOCK", "PARRY", "DEF", "DEFEND", "DEFENCE",
            "EAT", "DRINK", "DEATH");
    /** Casting Tele Block is an attack with the word in its name. */
    private static final String CASTING = "CASTING";

    private static final Set<Integer> BETWEEN_ATTACKS = betweenAttacks();

    /**
     * Whether an animation of the player can be an attack: anything but blocking, eating, drinking and dying.
     * @param animId the animation id
     * @return false for an animation that is known not to be an attack
     */
    public static boolean isAttack(int animId) {
        return animId != -1 && !BETWEEN_ATTACKS.contains(animId);
    }

    /**
     * Whether a RuneLite animation name belongs to an animation that is no attack.
     * @param name the constant's name in {@link AnimationID}
     * @return true for a block, a parry, eating, drinking or a death
     */
    static boolean namesNoAttack(String name) {
        if (name.contains(CASTING)) {
            return false;
        }
        for (String word : name.split("_")) {
            if (NOT_AN_ATTACK.contains(word) || word.endsWith("BLOCK") || word.endsWith("PARRY")) {
                return true;
            }
        }
        return false;
    }

    private static Set<Integer> betweenAttacks() {
        Set<Integer> out = new HashSet<>();
        for (Field field : AnimationID.class.getFields()) {
            if (field.getType() == int.class && namesNoAttack(field.getName())) {
                try {
                    out.add(field.getInt(null));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException("AnimationID." + field.getName() + " is not readable", e);
                }
            }
        }
        return out;
    }
}
