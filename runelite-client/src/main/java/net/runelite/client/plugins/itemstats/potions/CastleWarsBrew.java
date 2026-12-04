package net.runelite.client.plugins.itemstats.potions;

import java.util.Comparator;
import java.util.stream.Stream;
import net.runelite.api.Client;
import static net.runelite.client.plugins.itemstats.Builders.boost;
import static net.runelite.client.plugins.itemstats.Builders.perc;
import net.runelite.client.plugins.itemstats.Effect;
import static net.runelite.client.plugins.itemstats.ItemStatChanges.SUPER_ATTACK_POT;
import static net.runelite.client.plugins.itemstats.ItemStatChanges.SUPER_DEFENCE_POT;
import static net.runelite.client.plugins.itemstats.ItemStatChanges.SUPER_STRENGTH_POT;
import net.runelite.client.plugins.itemstats.StatChange;
import net.runelite.client.plugins.itemstats.StatsChanges;
import static net.runelite.client.plugins.itemstats.stats.Stats.MAGIC;
import static net.runelite.client.plugins.itemstats.stats.Stats.RANGED;

public class CastleWarsBrew implements Effect
{
	@Override
	public StatsChanges calculate(Client client)
	{
		StatsChanges changes = new StatsChanges(0);

		changes.setStatChanges(Stream.of(
				SUPER_ATTACK_POT, SUPER_STRENGTH_POT, SUPER_DEFENCE_POT,
				boost(RANGED, perc(.10, 4)), boost(MAGIC, perc(.10, 1)),
				new SuperRestore(.25, 8), new StaminaPotion(20)
			).flatMap(e -> Stream.of(e.calculate(client).getStatChanges()))
			.toArray(StatChange[]::new));
		changes.setPositivity(Stream.of(changes.getStatChanges())
			.map(StatChange::getPositivity)
			.max(Comparator.naturalOrder())
			.get());
		return changes;
	}
}
