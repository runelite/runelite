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

import com.google.common.annotations.VisibleForTesting;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ScriptID;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.eventbus.Subscribe;

/**
 * Updates the farming, compost and payment trackers with the patch data that is sent by the Geomancy spell.
 */
@Slf4j
@Singleton
@RequiredArgsConstructor(
	access = AccessLevel.PRIVATE,
	onConstructor = @__({@Inject})
)
public class GeomancyTracker
{
	private static final int FLAG_DISEASED = 1;
	private static final int FLAG_DEAD = 1 << 1;
	private static final int FLAG_GARDENER_PROTECTED = 1 << 2;
	private static final int FLAG_COMPOST = 1 << 5;
	private static final int FLAG_SUPERCOMPOST = 1 << 6;
	private static final int FLAG_ULTRACOMPOST = 1 << 7;

	private final FarmingWorld farmingWorld;
	private final FarmingTracker farmingTracker;
	private final CompostTracker compostTracker;
	private final PaymentTracker paymentTracker;

	private boolean changed;

	@Subscribe
	public void onScriptPreFired(ScriptPreFired scriptPreFired)
	{
		if (scriptPreFired.getScriptId() != ScriptID.FARMING_VIEW_SETPANEL)
		{
			return;
		}

		Object[] args = scriptPreFired.getScriptEvent().getArguments(); // args[0] is the script id
		int geomancyId = (int) args[1];
		int cropId = (int) args[2];
		WorldPoint coord = WorldPoint.fromCoord((int) args[3]);
		int flags = (int) args[4];

		int stage = coord.getX() % 64;
		int stages = coord.getY() % 64;

		FarmingPatch patch = farmingWorld.getPatchByGeomancyId(geomancyId);
		if (patch == null)
		{
			log.warn("Unknown Geomancy patch id {}", geomancyId);
			return;
		}

		// The contents of compost bins are not sent in enough detail to be tracked
		if (patch.getImplementation() == PatchImplementation.COMPOST || patch.getImplementation() == PatchImplementation.BIG_COMPOST)
		{
			return;
		}

		Integer varbitValue = convertGeomancyData(patch.getImplementation(), cropId, stage, stages, flags);
		if (varbitValue == null)
		{
			log.warn("Unknown Geomancy state for {}: crop {} stage {}/{} flags {}", patch, cropId, stage, stages, flags);
			return;
		}

		farmingTracker.updatePatch(patch, varbitValue);

		// Geomancy still sends these for crops which are being harvested, but FarmingTracker clears them.
		// Use the stored state, since it may have been kept.
		PatchPrediction stored = farmingTracker.predictPatch(patch);
		boolean growing = stored != null && (stored.getCropState() == CropState.GROWING || stored.getCropState() == CropState.DISEASED);
		compostTracker.setCompostState(patch, growing ? getCompostState(flags) : null);
		paymentTracker.setProtectedState(patch, growing && (flags & FLAG_GARDENER_PROTECTED) != 0);
		changed = true;
	}

	/**
	 * Applies any data received since the last call. Returns true if there was any.
	 */
	public boolean updateData()
	{
		if (!changed)
		{
			return false;
		}

		changed = false;
		farmingTracker.updateCompletionTime();
		return true;
	}

	/**
	 * Finds a value of the patch's varbit which represents the state sent by Geomancy.
	 *
	 * @param stage  the current growth stage, starting at 1
	 * @param stages the stage at which the crop is fully grown
	 */
	@Nullable
	@VisibleForTesting
	static Integer convertGeomancyData(PatchImplementation implementation, int cropId, int stage, int stages, int flags)
	{
		if (cropId == ItemID.BUCKET_EMPTY)
		{
			// Grapevine and coral patches do not grow weeds, so their empty state is the final one
			boolean growsWeeds = implementation != PatchImplementation.GRAPES && implementation != PatchImplementation.CORAL;
			return findVarbitValue(implementation, new PatchState(Produce.WEEDS, CropState.GROWING, growsWeeds ? 0 : 3));
		}

		if (cropId == ItemID.WEEDS)
		{
			return findVarbitValue(implementation, new PatchState(Produce.WEEDS, CropState.GROWING, 3));
		}

		Produce produce = getProduce(cropId);
		if (produce == null)
		{
			return null;
		}

		if (produce == Produce.SCARECROW)
		{
			return findVarbitValue(implementation, new PatchState(produce, CropState.GROWING, 0));
		}

		if ((flags & FLAG_DEAD) != 0)
		{
			return findVarbitValue(implementation, new PatchState(produce, CropState.DEAD, stage - 1));
		}

		if ((flags & FLAG_DISEASED) != 0)
		{
			return findVarbitValue(implementation, new PatchState(produce, CropState.DISEASED, stage - 1));
		}

		if (stage < stages)
		{
			return findVarbitValue(implementation, new PatchState(produce, CropState.GROWING, stage - 1));
		}

		// Fully grown. Geomancy doesn't say if the crop's health was checked, or how much is left to harvest,
		// so use the state the crop is in when it finishes growing.
		Integer grown = findVarbitValue(implementation, new PatchState(produce, CropState.GROWING, produce.getStages() - 1));
		for (int i = produce.getHarvestStages() - 1; grown == null && i >= 0; i--)
		{
			grown = findVarbitValue(implementation, new PatchState(produce, CropState.HARVESTABLE, i));
		}
		return grown;
	}

	@Nullable
	private static Integer findVarbitValue(PatchImplementation implementation, PatchState state)
	{
		for (int value = 0; value < 256; value++)
		{
			if (state.equals(implementation.forVarbitValue(value)))
			{
				return value;
			}
		}
		return null;
	}

	/**
	 * Geomancy uses different items than {@link Produce} for some crops
	 */
	@Nullable
	@VisibleForTesting
	static Produce getProduce(int cropId)
	{
		switch (cropId)
		{
			case ItemID.VIAL_EMPTY:
				return Produce.ANYHERB; // Dead herbs
			case ItemID.VODKA:
				return Produce.SPIRIT_TREE;
			case ItemID.CELASTRUS_WOOD:
				return Produce.CELASTRUS;
			case ItemID.PRIF_CRYSTAL_SHARD:
				return Produce.CRYSTAL_TREE;
			default:
				return Produce.getByItemID(cropId);
		}
	}

	@Nullable
	private static CompostState getCompostState(int flags)
	{
		if ((flags & FLAG_ULTRACOMPOST) != 0)
		{
			return CompostState.ULTRACOMPOST;
		}
		if ((flags & FLAG_SUPERCOMPOST) != 0)
		{
			return CompostState.SUPERCOMPOST;
		}
		if ((flags & FLAG_COMPOST) != 0)
		{
			return CompostState.COMPOST;
		}
		return null;
	}
}
