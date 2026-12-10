package cubicdreams.fairycompanion;

import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * 0.40.4 (compatibility assessment): machines that act as a stand-in player (Create's Deployer,
 * Mekanism, Industrial Foregoing and others) are ignored by fairies, circles and heart stones, and by the fairy items. A
 * Deployer could otherwise catch wild fairies by the jarful, start befriending one for nobody (she'd hover at the machine),
 * win a fairy for a player who doesn't exist, or anger a circle for everyone nearby.
 */
public final class Machines {
    private Machines() {}

    /** Game tests stand in for players with a fake player of their own; only they switch this on. */
    public static boolean allowFakePlayersForTests;

    public static boolean is(Player p) { return p instanceof FakePlayer && !allowFakePlayersForTests; }
}
