/*
 * Copyright (c) 2023, Moshe Ben-Zacharia <moshebenzacharia@gmail.com>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package net.runelite.client.plugins.timetracking.farming;

import com.google.inject.Guice;
import com.google.inject.Inject;
import com.google.inject.testing.fieldbinder.Bind;
import com.google.inject.testing.fieldbinder.BoundFieldModule;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.HashTable;
import net.runelite.api.ScriptEvent;
import net.runelite.api.ScriptID;
import net.runelite.api.WidgetNode;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.Notifier;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.timetracking.SummaryState;
import net.runelite.client.plugins.timetracking.Tab;
import net.runelite.client.plugins.timetracking.TimeTrackingConfig;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.class)
public class GeomancyTrackerTest
{
	private static final int DISEASED = 1;
	private static final int DEAD = 1 << 1;
	private static final int PROTECTED = 1 << 2;
	private static final int ULTRACOMPOST = 1 << 7;

	private static final int FALADOR_TREE = 1;
	private static final int CATHERBY_FRUIT_TREE = 7;
	private static final int FALADOR_COMPOST = 39;
	private static final int FALADOR_HERB = 43;
	private static final int VINERY_EAST_1 = 56;
	private static final int GREAT_CONCH_CORAL = 185;

	// The items in enum 1238, without those of compost bins
	private static final int[] CROP_ITEMS = {
		ItemID.POTATO, ItemID.ONION, ItemID.CABBAGE, ItemID.TOMATO, ItemID.SWEETCORN,
		ItemID.STRAWBERRY, ItemID.WATERMELON, ItemID.SNAPE_GRASS, ItemID.MARIGOLD, ItemID.ROSEMARY,
		ItemID.NASTURTIUM, ItemID.WHITELILLY, ItemID.WOADLEAF, ItemID.LIMPWURT_ROOT, ItemID.SCARECROW_COMPLETE,
		ItemID.GUAM_LEAF, ItemID.MARENTILL, ItemID.TARROMIN, ItemID.HARRALANDER, ItemID.RANARR_WEED,
		ItemID.TOADFLAX, ItemID.IRIT_LEAF, ItemID.AVANTOE, ItemID.KWUARM, ItemID.SNAPDRAGON,
		ItemID.CADANTINE, ItemID.LANTADYME, ItemID.DWARF_WEED, ItemID.TORSTOL, ItemID.HUASCA,
		ItemID.EADGAR_GOUTWEED_HERB, ItemID.VIAL_EMPTY, ItemID.HAMMERSTONE_HOPS, ItemID.ASGARNIAN_HOPS, ItemID.YANILLIAN_HOPS,
		ItemID.KRANDORIAN_HOPS, ItemID.WILDBLOOD_HOPS, ItemID.BARLEY, ItemID.JUTE_FIBRE, ItemID.FLAX,
		ItemID.HEMP, ItemID.COTTON_BOLL, ItemID.REDBERRIES, ItemID.CADAVABERRIES, ItemID.DWELLBERRIES,
		ItemID.JANGERBERRIES, ItemID.WHITE_BERRIES, ItemID.POISONIVY_BERRIES, ItemID.COOKING_APPLE, ItemID.BANANA,
		ItemID.ORANGE, ItemID.CURRY_LEAF, ItemID.PINEAPPLE, ItemID.PAPAYA, ItemID.COCONUT,
		ItemID.DRAGONFRUIT, ItemID.OAK_LOGS, ItemID.WILLOW_LOGS, ItemID.MAPLE_LOGS, ItemID.YEW_LOGS,
		ItemID.MAGIC_LOGS, ItemID.VODKA, ItemID.BITTERCAP_MUSHROOM, ItemID.CACTUS_SPINE, ItemID.CACTUS_POTATO,
		ItemID.NIGHTSHADE, ItemID.CALQUAT_FRUIT, ItemID.GRAPES, ItemID.GIANT_SEAWEED, ItemID.TEAK_LOGS,
		ItemID.MAHOGANY_LOGS, ItemID.CAMPHOR_LOGS, ItemID.IRONWOOD_LOGS, ItemID.ROSEWOOD_LOGS, ItemID.HESPORI,
		ItemID.REDWOOD_LOGS, ItemID.CELASTRUS_WOOD, ItemID.ANIMA_KRONOS, ItemID.ANIMA_IASOR, ItemID.ANIMA_ATTAS,
		ItemID.PRIF_CRYSTAL_SHARD, ItemID.CORAL_ELKHORN, ItemID.CORAL_PILLAR, ItemID.CORAL_UMBRAL
	};

	@Inject
	private GeomancyTracker geomancyTracker;

	@Inject
	private FarmingTracker farmingTracker;

	@Inject
	private FarmingWorld farmingWorld;

	@Inject
	private CompostTracker compostTracker;

	@Inject
	private PaymentTracker paymentTracker;

	@Mock
	@Bind
	private Client client;

	@Mock
	@Bind
	private ItemManager itemManager;

	@Mock
	@Bind
	private ConfigManager configManager;

	@Mock
	@Bind
	private TimeTrackingConfig config;

	@Mock
	@Bind
	private Notifier notifier;

	private final Map<String, Object> storedConfig = new HashMap<>();

	@Before
	public void before()
	{
		Guice.createInjector(BoundFieldModule.of(this)).injectMembers(this);

		lenient().when(client.getWorldType()).thenReturn(EnumSet.noneOf(WorldType.class));
		lenient().when(configManager.getRSProfileKey()).thenReturn("profile");
		lenient().when(configManager.getConfiguration(eq(TimeTrackingConfig.CONFIG_GROUP), eq("profile"), anyString()))
			.thenAnswer(i -> storedConfig.get(i.<String>getArgument(2)));
		lenient().when(configManager.getRSProfileConfiguration(eq(TimeTrackingConfig.CONFIG_GROUP), anyString(), any()))
			.thenAnswer(i -> storedConfig.get(i.<String>getArgument(1)));
		lenient().doAnswer(i -> storedConfig.put(i.getArgument(1), i.getArgument(2)))
			.when(configManager).setRSProfileConfiguration(eq(TimeTrackingConfig.CONFIG_GROUP), anyString(), any());
		lenient().doAnswer(i -> storedConfig.remove(i.<String>getArgument(1)))
			.when(configManager).unsetRSProfileConfiguration(eq(TimeTrackingConfig.CONFIG_GROUP), anyString());
	}

	@Test
	public void testSkippedGrowthStages()
	{
		// Planted just now, so RuneLite expects the tree to take hours to grow
		FarmingPatch patch = store(FALADOR_TREE, Produce.YEW, CropState.GROWING, 0);
		farmingTracker.updateCompletionTime();
		assertEquals(SummaryState.IN_PROGRESS, farmingTracker.getSummary(Tab.TREE));

		send(FALADOR_TREE, ItemID.YEW_LOGS, 11, 11, 0);

		assertTrue(geomancyTracker.updateData());
		assertFalse(geomancyTracker.updateData());
		assertEquals(SummaryState.COMPLETED, farmingTracker.getSummary(Tab.TREE));
		assertState(patch, Produce.YEW, CropState.GROWING, 10);
	}

	@Test
	public void testGrowing()
	{
		send(FALADOR_HERB, ItemID.RANARR_WEED, 3, 5, PROTECTED | ULTRACOMPOST);

		FarmingPatch patch = farmingWorld.getPatchByGeomancyId(FALADOR_HERB);
		assertState(patch, Produce.RANARR, CropState.GROWING, 2);
		assertEquals(CompostState.ULTRACOMPOST, compostTracker.getCompostState(patch));
		assertTrue(paymentTracker.getProtectedState(patch));
	}

	@Test
	public void testDiseasedAndDead()
	{
		FarmingPatch patch = farmingWorld.getPatchByGeomancyId(FALADOR_HERB);

		send(FALADOR_HERB, ItemID.RANARR_WEED, 3, 5, DISEASED | ULTRACOMPOST);
		assertState(patch, Produce.RANARR, CropState.DISEASED, 2);
		assertEquals(CompostState.ULTRACOMPOST, compostTracker.getCompostState(patch));

		send(FALADOR_HERB, ItemID.VIAL_EMPTY, 3, 5, DEAD | ULTRACOMPOST);
		assertState(patch, Produce.ANYHERB, CropState.DEAD, 2);
		assertNull(compostTracker.getCompostState(patch));
	}

	@Test
	public void testEmptyPatch()
	{
		FarmingPatch patch = store(FALADOR_HERB, Produce.RANARR, CropState.GROWING, 2);
		send(FALADOR_HERB, ItemID.BUCKET_EMPTY, 0, 0, 0);
		assertState(patch, Produce.WEEDS, CropState.GROWING, 0);

		// These don't grow weeds
		send(VINERY_EAST_1, ItemID.BUCKET_EMPTY, 0, 0, 0);
		assertState(farmingWorld.getPatchByGeomancyId(VINERY_EAST_1), Produce.WEEDS, CropState.GROWING, 3);
		send(GREAT_CONCH_CORAL, ItemID.BUCKET_EMPTY, 0, 0, 0);
		assertState(farmingWorld.getPatchByGeomancyId(GREAT_CONCH_CORAL), Produce.WEEDS, CropState.GROWING, 3);
	}

	@Test
	public void testKeepsHarvestStage()
	{
		// Partially harvested fruit tree
		FarmingPatch patch = store(CATHERBY_FRUIT_TREE, Produce.APPLE, CropState.HARVESTABLE, 2);
		String stored = (String) storedConfig.get(patch.configKey());

		send(CATHERBY_FRUIT_TREE, ItemID.COOKING_APPLE, 7, 7, PROTECTED | ULTRACOMPOST);
		assertEquals(stored, storedConfig.get(patch.configKey()));
		assertNull(compostTracker.getCompostState(patch));
		assertFalse(paymentTracker.getProtectedState(patch));
	}

	@Test
	public void testNotifiesAgainWhenBehind()
	{
		FarmingPatch patch = farmingWorld.getPatchByGeomancyId(FALADOR_HERB);
		ProfilePatch profilePatch = new ProfilePatch(patch, "profile");

		farmingTracker.wasNotified.put(profilePatch, true);
		send(FALADOR_HERB, ItemID.RANARR_WEED, 5, 5, 0);
		assertTrue(farmingTracker.wasNotified.get(profilePatch));

		storedConfig.clear();
		send(FALADOR_HERB, ItemID.RANARR_WEED, 2, 5, 0);
		assertFalse(farmingTracker.wasNotified.get(profilePatch));
	}

	@Test
	public void testKeepsNearbyPatches()
	{
		HashTable<WidgetNode> componentTable = mock(HashTable.class);
		when(componentTable.iterator()).thenReturn(Collections.emptyIterator());
		when(client.getComponentTable()).thenReturn(componentTable);
		farmingTracker.updateData(new WorldPoint(3058, 3307, 0), 10);

		send(FALADOR_HERB, ItemID.RANARR_WEED, 3, 5, 0);
		send(CATHERBY_FRUIT_TREE, ItemID.COOKING_APPLE, 3, 7, 0);
		assertState(farmingWorld.getPatchByGeomancyId(FALADOR_HERB), Produce.WEEDS, CropState.GROWING, 3);
		assertState(farmingWorld.getPatchByGeomancyId(CATHERBY_FRUIT_TREE), Produce.APPLE, CropState.GROWING, 2);
	}

	@Test
	public void testIgnoresUnknownData()
	{
		send(FALADOR_COMPOST, ItemID.BUCKET_COMPOST, 1, 1, 0);
		send(9999, ItemID.RANARR_WEED, 3, 5, 0);
		send(FALADOR_HERB, ItemID.ABYSSAL_WHIP, 3, 5, 0);
		assertFalse(geomancyTracker.updateData());
		assertTrue(storedConfig.isEmpty());
	}

	@Test
	public void testAllCrops()
	{
		Map<Produce, Integer> items = new HashMap<>();
		for (int item : CROP_ITEMS)
		{
			Produce produce = GeomancyTracker.getProduce(item);
			assertNotNull("item " + item, produce);
			items.put(produce, item);
		}

		for (PatchImplementation impl : PatchImplementation.values())
		{
			if (impl == PatchImplementation.COMPOST || impl == PatchImplementation.BIG_COMPOST)
			{
				continue;
			}

			for (int value = 0; value < 256; value++)
			{
				PatchState state = impl.forVarbitValue(value);
				if (state == null || state.getProduce() == Produce.WEEDS || state.getProduce() == Produce.SCARECROW)
				{
					continue;
				}

				String name = impl + "[" + value + "]";
				Produce produce = state.getProduce();
				assertTrue(name, items.containsKey(produce));

				int stages = produce.getStages();
				boolean grown = state.getCropState() == CropState.HARVESTABLE
					|| (state.getCropState() == CropState.GROWING && state.getStage() == stages - 1);
				int stage = grown ? stages : state.getStage() + 1;
				int flags = state.getCropState() == CropState.DISEASED ? DISEASED : state.getCropState() == CropState.DEAD ? DEAD : 0;

				Integer converted = GeomancyTracker.convertGeomancyData(impl, items.get(produce), stage, stages, flags);
				assertNotNull(name, converted);
				PatchState convertedState = impl.forVarbitValue(converted);
				if (grown)
				{
					assertEquals(name, produce, convertedState.getProduce());
					assertTrue(name, convertedState.getCropState() == CropState.HARVESTABLE || convertedState.getStage() == stages - 1);
				}
				else
				{
					assertEquals(name, state, convertedState);
				}
			}
		}
	}

	private void assertState(FarmingPatch patch, Produce produce, CropState cropState, int stage)
	{
		String stored = (String) storedConfig.get(patch.configKey());
		int value = Integer.parseInt(stored.split(":")[0]);
		assertEquals(new PatchState(produce, cropState, stage), patch.getImplementation().forVarbitValue(value));
	}

	private FarmingPatch store(int geomancyId, Produce produce, CropState cropState, int stage)
	{
		FarmingPatch patch = farmingWorld.getPatchByGeomancyId(geomancyId);
		PatchState state = new PatchState(produce, cropState, stage);
		for (int value = 0; value < 256; value++)
		{
			if (state.equals(patch.getImplementation().forVarbitValue(value)))
			{
				storedConfig.put(patch.configKey(), value + ":" + System.currentTimeMillis() / 1000);
				return patch;
			}
		}
		throw new IllegalArgumentException(state.toString());
	}

	private void send(int geomancyId, int cropId, int stage, int stages, int flags)
	{
		// yield and watered share the coord with the stages
		int coord = 1 << 28 | (3 * 64 + stage) << 14 | stages;
		ScriptEvent scriptEvent = mock(ScriptEvent.class);
		when(scriptEvent.getArguments()).thenReturn(new Object[]{ScriptID.FARMING_VIEW_SETPANEL, geomancyId, cropId, coord, flags, "patch"});
		ScriptPreFired event = new ScriptPreFired(ScriptID.FARMING_VIEW_SETPANEL);
		event.setScriptEvent(scriptEvent);
		geomancyTracker.onScriptPreFired(event);
	}
}
