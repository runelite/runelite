/*
 * Copyright (c) 2018, Lotto <https://github.com/devLotto>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *   list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *   this list of conditions and the following disclaimer in the documentation
 *   and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package net.runelite.client.plugins.entityhider;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableSet;
import com.google.inject.Provides;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GraphicsObject;
import net.runelite.api.HitsplatID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.Renderable;
import net.runelite.api.Scene;
import net.runelite.api.Skill;
import net.runelite.api.WorldEntity;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.callback.RenderCallback;
import net.runelite.client.callback.RenderCallbackManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PartyChanged;
import net.runelite.client.game.NPCManager;
import net.runelite.client.game.NpcUtil;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.WSClient;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

@PluginDescriptor(
	name = "Entity Hider",
	description = "Hide players, NPCs, and/or projectiles",
	tags = {"npcs", "players", "projectiles"},
	enabledByDefault = false
)
public class EntityHiderPlugin extends Plugin
{
	private static final Set<Integer> THRALL_IDS = ImmutableSet.of(
		NpcID.ARCEUUS_THRALL_GHOST_LESSER, NpcID.ARCEUUS_THRALL_SKELETON_LESSER, NpcID.ARCEUUS_THRALL_ZOMBIE_LESSER,  // Lesser Thrall (ghost, skeleton, zombie)
		NpcID.ARCEUUS_THRALL_GHOST_SUPERIOR, NpcID.ARCEUUS_THRALL_SKELETON_SUPERIOR, NpcID.ARCEUUS_THRALL_ZOMBIE_SUPERIOR,  // Superior Thrall (ghost, skeleton, zombie)
		NpcID.ARCEUUS_THRALL_GHOST_GREATER, NpcID.ARCEUUS_THRALL_SKELETON_GREATER, NpcID.ARCEUUS_THRALL_ZOMBIE_GREATER,   // Greater Thrall (ghost, skeleton, zombie)
		NpcID.THRALL_IMP_MAGIC_LESSER, NpcID.THRALL_IMP_RANGED_LESSER, NpcID.THRALL_IMP_MELEE_LESSER, // Leagues 6 Cosmetic Override for lesser thralls
		NpcID.THRALL_IMP_MAGIC_SUPERIOR, NpcID.THRALL_IMP_RANGED_SUPERIOR, NpcID.THRALL_IMP_MELEE_SUPERIOR, // Leagues 6 Cosmetic Override for superior thralls
		NpcID.THRALL_IMP_MAGIC_GREATER, NpcID.THRALL_IMP_RANGED_GREATER, NpcID.THRALL_IMP_MELEE_GREATER // Leagues 6 Cosmetic Override for greater thralls
	);
	private static final Set<Integer> RANDOM_EVENT_NPC_IDS = ImmutableSet.of(
		NpcID.MACRO_BEEKEEPER_INVITATION,
		NpcID.MACRO_COMBILOCK_PIRATE,
		NpcID.MACRO_JEKYLL, NpcID.MACRO_JEKYLL_UNDERWATER,
		NpcID.MACRO_DWARF,
		NpcID.PATTERN_INVITATION,
		NpcID.MACRO_EVIL_BOB_OUTSIDE, NpcID.MACRO_EVIL_BOB_PRISON,
		NpcID.PINBALL_INVITATION,
		NpcID.MACRO_FORESTER_INVITATION,
		NpcID.MACRO_FROG_CRIER, NpcID.MACRO_FROG_GENERIC, NpcID.MACRO_FROG_SULKING, NpcID.MACRO_FROG_NONCOMBAT, NpcID.MACRO_FROG_NOHAT, NpcID.MACRO_FROG_PRIN_HE, NpcID.MACRO_FROG_PRIN_SHE, NpcID.MACRO_FROG_PRIN_A, NpcID.MACRO_FROG_PRIN_B,
		NpcID.MACRO_GENI, NpcID.MACRO_GENI_UNDERWATER,
		NpcID.MACRO_GILES, NpcID.MACRO_GILES_UNDERWATER,
		NpcID.MACRO_GRAVEDIGGER_INVITATION,
		NpcID.MACRO_MILES, NpcID.MACRO_MILES_UNDERWATER,
		NpcID.MACRO_MYSTERIOUS_OLD_MAN, NpcID.MACRO_MYSTERIOUS_OLD_MAN_UNDERWATER,
		NpcID.MACRO_MAZE_INVITATION, NpcID.MACRO_MIME_INVITATION,
		NpcID.MACRO_NILES, NpcID.MACRO_NILES_UNDERWATER,
		NpcID.MACRO_PILLORY_GUARD,
		NpcID.GRAB_POSTMAN,
		NpcID.MACRO_MAGNESON_INVITATION,
		NpcID.MACRO_HIGHWAYMAN, NpcID.MACRO_HIGHWAYMAN_UNDERWATER,
		NpcID.MACRO_SANDWICH_LADY_NPC,
		NpcID.MACRO_DRILLDEMON_INVITATION,
		NpcID.MACRO_COUNTCHECK_SURFACE, NpcID.MACRO_COUNTCHECK_UNDERWATER
	);
	private static final Set<Integer> SMALL_NYLOCAS_IDS = ImmutableSet.of(
		NpcID.TOB_NYLOCAS_INCOMING_MELEE, NpcID.TOB_NYLOCAS_INCOMING_RANGED, NpcID.TOB_NYLOCAS_INCOMING_MAGIC,
		NpcID.TOB_NYLOCAS_FIGHTING_MELEE, NpcID.TOB_NYLOCAS_FIGHTING_RANGED, NpcID.TOB_NYLOCAS_FIGHTING_MAGIC,
		NpcID.TOB_NYLOCAS_INCOMING_MELEE_HARD, NpcID.TOB_NYLOCAS_INCOMING_RANGED_HARD, NpcID.TOB_NYLOCAS_INCOMING_MAGIC_HARD,
		NpcID.TOB_NYLOCAS_FIGHTING_MELEE_HARD, NpcID.TOB_NYLOCAS_FIGHTING_RANGED_HARD, NpcID.TOB_NYLOCAS_FIGHTING_MAGIC_HARD
	);
	private static final Set<Integer> BIG_NYLOCAS_IDS = ImmutableSet.of(
		NpcID.TOB_NYLOCAS_BIG_INCOMING_MELEE, NpcID.TOB_NYLOCAS_BIG_INCOMING_RANGED, NpcID.TOB_NYLOCAS_BIG_INCOMING_MAGIC,
		NpcID.TOB_NYLOCAS_BIG_FIGHTING_MELEE, NpcID.TOB_NYLOCAS_BIG_FIGHTING_RANGED, NpcID.TOB_NYLOCAS_BIG_FIGHTING_MAGIC,
		NpcID.TOB_NYLOCAS_BIG_INCOMING_MELEE_HARD, NpcID.TOB_NYLOCAS_BIG_INCOMING_RANGED_HARD, NpcID.TOB_NYLOCAS_BIG_INCOMING_MAGIC_HARD,
		NpcID.TOB_NYLOCAS_BIG_FIGHTING_MELEE_HARD, NpcID.TOB_NYLOCAS_BIG_FIGHTING_RANGED_HARD, NpcID.TOB_NYLOCAS_BIG_FIGHTING_MAGIC_HARD
	);
	// weapons whose xp drop can't be attributed to a single target
	private static final Set<Integer> MULTI_TARGET_WEAPONS = ImmutableSet.of(
		ItemID.SCYTHE_OF_VITUR, ItemID.SCYTHE_OF_VITUR_OR, ItemID.SCYTHE_OF_VITUR_BL, ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR,
		ItemID.CHINCHOMPA_CAPTURED, ItemID.CHINCHOMPA_BIG_CAPTURED, ItemID.CHINCHOMPA_BLACK,
		ItemID.DINHS_BULWARK, ItemID.DINHS_BULWARK_ORNAMENT, ItemID.ROTTEN_DINHS_BULWARK,
		ItemID.VENATOR_BOW, ItemID.VENATOR_BOW_ORNAMENT, ItemID.ROTTEN_VENATOR_BOW
	);
	private static final int[] TOB_PARTY_VARBITS = {
		VarbitID.TOB_CLIENT_P0, VarbitID.TOB_CLIENT_P1, VarbitID.TOB_CLIENT_P2, VarbitID.TOB_CLIENT_P3, VarbitID.TOB_CLIENT_P4
	};
	private static final int UNHIDE_TICKS = 5;

	@Inject
	private Client client;

	@Inject
	private EntityHiderConfig config;

	@Inject
	private RenderCallbackManager renderCallbackManager;

	@Inject
	private ClientThread clientThread;

	@Inject
	private NPCManager npcManager;

	@Inject
	private WSClient wsClient;

	@Inject
	private NpcUtil npcUtil;

	@Inject
	private PartyService partyService;

	private boolean hideOthers;
	private boolean hideOthers2D;
	private boolean hidePartyMembers;
	private boolean hideFriends;
	private boolean hideFriendsChatMembers;
	private boolean hideClanMembers;
	private boolean hideIgnoredPlayers;
	private boolean hideLocalPlayer;
	private boolean hideLocalPlayer2D;
	private boolean hideNPCs;
	private boolean hideNPCs2D;
	private boolean hideBoats;
	private boolean hideDeadNpcs;
	private boolean hidePartyKilledNpcs;
	private boolean hidePets;
	private boolean hideThralls;
	private boolean hideRandomEvents;
	private boolean hideAttackers;
	private boolean hideProjectiles;

	private final RenderCallback renderCallback = new RenderCallback()
	{
		@Override
		public boolean addEntity(Renderable renderable, boolean ui)
		{
			return shouldDraw(renderable, ui);
		}
	};

	private final Map<Skill, Integer> previousXp = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> xpGained = new EnumMap<>(Skill.class);
	private final Map<NPC, PartyDamage> partyDamage = new HashMap<>();

	private static class PartyDamage
	{
		int hp;
		int queued;
		int hiddenTicks = -1;
	}

	@Provides
	EntityHiderConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(EntityHiderConfig.class);
	}

	@Override
	protected void startUp()
	{
		updateConfig();

		renderCallbackManager.register(renderCallback);
		wsClient.registerMessage(NpcDamageUpdate.class);
	}

	@Override
	protected void shutDown()
	{
		renderCallbackManager.unregister(renderCallback);
		wsClient.unregisterMessage(NpcDamageUpdate.class);
		previousXp.clear();
		xpGained.clear();
		partyDamage.clear();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (e.getGroup().equals(EntityHiderConfig.GROUP))
		{
			updateConfig();
			if (!hidePartyKilledNpcs)
			{
				partyDamage.clear();
			}
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		switch (event.getGameState())
		{
			case LOGIN_SCREEN:
			case HOPPING:
				previousXp.clear();
				// fall through
			case LOADING:
				partyDamage.clear();
				break;
		}
	}

	@Subscribe
	public void onPartyChanged(PartyChanged event)
	{
		partyDamage.clear();
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		partyDamage.remove(event.getNpc());
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Integer previous = previousXp.put(event.getSkill(), event.getXp());
		if (previous != null && event.getXp() > previous)
		{
			xpGained.merge(event.getSkill(), event.getXp() - previous, Integer::sum);
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!xpGained.isEmpty())
		{
			int damage = estimateDamage(
				xpGained.getOrDefault(Skill.ATTACK, 0),
				xpGained.getOrDefault(Skill.STRENGTH, 0),
				xpGained.getOrDefault(Skill.DEFENCE, 0),
				xpGained.getOrDefault(Skill.RANGED, 0),
				xpGained.getOrDefault(Skill.MAGIC, 0),
				xpGained.getOrDefault(Skill.HITPOINTS, 0));
			xpGained.clear();

			Player local = client.getLocalPlayer();
			if (damage > 0 && hidePartyKilledNpcs && partyService.isInParty()
				&& local != null && local.getInteracting() instanceof NPC && !isUsingMultiTargetWeapon())
			{
				NPC target = (NPC) local.getInteracting();
				queueDamage(target, damage);
				partyService.send(new NpcDamageUpdate(target.getIndex(), damage, client.getWorld()));
			}
		}

		partyDamage.entrySet().removeIf(e ->
		{
			PartyDamage d = e.getValue();
			// a wrong estimate must not hide a live npc for long
			return d.hiddenTicks >= 0 && ++d.hiddenTicks > UNHIDE_TICKS && e.getKey().getHealthRatio() != 0;
		});
	}

	@Subscribe
	public void onNpcDamageUpdate(NpcDamageUpdate event)
	{
		if (partyService.getLocalMember() == null
			|| partyService.getLocalMember().getMemberId() == event.getMemberId())
		{
			return;
		}

		clientThread.invoke(() ->
		{
			if (!hidePartyKilledNpcs || event.getWorld() != client.getWorld())
			{
				return;
			}

			NPC npc = client.getTopLevelWorldView().npcs().byIndex(event.getNpcIndex());
			if (npc != null)
			{
				queueDamage(npc, event.getDamage());
			}
		});
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		Actor actor = event.getActor();
		PartyDamage d = actor instanceof NPC ? partyDamage.get(actor) : null;
		if (d == null)
		{
			return;
		}

		int amount = event.getHitsplat().getAmount();
		if (event.getHitsplat().getHitsplatType() == HitsplatID.HEAL)
		{
			d.hp += amount;
		}
		else
		{
			d.hp -= amount;
			d.queued = Math.max(0, d.queued - amount);
		}
	}

	@VisibleForTesting
	void queueDamage(NPC npc, int damage)
	{
		PartyDamage d = partyDamage.get(npc);
		if (d == null)
		{
			Integer maxHp = getMaxHp(npc);
			if (maxHp == null)
			{
				return;
			}

			d = new PartyDamage();
			d.hp = maxRemainingHp(maxHp, npc.getHealthRatio(), npc.getHealthScale());
			partyDamage.put(npc, d);
		}

		d.queued += damage;
		if (d.hiddenTicks < 0 && d.queued >= d.hp)
		{
			d.hiddenTicks = 0;
		}
	}

	private Integer getMaxHp(NPC npc)
	{
		int id = npc.getId();
		if (SMALL_NYLOCAS_IDS.contains(id) || BIG_NYLOCAS_IDS.contains(id))
		{
			int partySize = 0;
			for (int varbit : TOB_PARTY_VARBITS)
			{
				if (client.getVarbitValue(varbit) != 0)
				{
					partySize++;
				}
			}
			return partySize == 0 ? null : nylocasHp(BIG_NYLOCAS_IDS.contains(id), partySize);
		}
		return npcManager.getHealth(id);
	}

	private boolean isUsingMultiTargetWeapon()
	{
		ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		Item weapon = worn == null ? null : worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx());
		return weapon != null && MULTI_TARGET_WEAPONS.contains(weapon.getId());
	}

	/**
	 * Estimates the damage of a hit from the combat xp gained in one tick, or returns 0 if it can't be done reliably.
	 * Melee and ranged give 4 xp per damage across their skills, powered staves give 2 magic xp per damage,
	 * and hitpoints gets 4/3 xp per damage. Spells with base xp, splashes and defensive casting are rejected.
	 */
	@VisibleForTesting
	static int estimateDamage(int attack, int strength, int defence, int ranged, int magic, int hitpoints)
	{
		int xp = attack + strength + defence + ranged;
		int damage;
		if (magic > 0)
		{
			if (xp > 0 || magic % 2 != 0)
			{
				return 0;
			}
			damage = magic / 2;
		}
		else
		{
			if (xp % 4 != 0)
			{
				return 0;
			}
			damage = xp / 4;
		}

		// xp is tracked in tenths, so the whole hitpoints xp can be off by up to 1
		if (Math.abs(hitpoints * 3 - damage * 4) > 3)
		{
			return 0;
		}
		return damage;
	}

	@VisibleForTesting
	static int nylocasHp(boolean big, int partySize)
	{
		int hp = big ? 22 : 11;
		if (partySize <= 3)
		{
			return hp * 3 / 4;
		}
		if (partySize == 4)
		{
			return hp * 7 / 8;
		}
		return hp;
	}

	/**
	 * Upper bound of an npc's hp from its health bar, so that it is never hidden early
	 */
	@VisibleForTesting
	static int maxRemainingHp(int maxHp, int ratio, int scale)
	{
		if (ratio < 0 || scale <= 1)
		{
			return maxHp;
		}
		if (ratio == 0)
		{
			return 0;
		}
		return Math.min(maxHp, (maxHp * ratio - 1) / (scale - 1));
	}

	private boolean isHiddenByParty(NPC npc)
	{
		PartyDamage d = partyDamage.get(npc);
		return d != null && d.hiddenTicks >= 0;
	}

	private void updateConfig()
	{
		hideOthers = config.hideOthers();
		hideOthers2D = config.hideOthers2D();

		hidePartyMembers = config.hidePartyMembers();
		hideFriends = config.hideFriends();
		hideFriendsChatMembers = config.hideFriendsChatMembers();
		hideClanMembers = config.hideClanChatMembers();
		hideIgnoredPlayers = config.hideIgnores();

		hideLocalPlayer = config.hideLocalPlayer();
		hideLocalPlayer2D = config.hideLocalPlayer2D();

		hideNPCs = config.hideNPCs();
		hideNPCs2D = config.hideNPCs2D();
		hideDeadNpcs = config.hideDeadNpcs();
		hidePartyKilledNpcs = config.hidePartyKilledNpcs();

		hideBoats = config.hideWorldEntities();

		hidePets = config.hidePets();

		hideThralls = config.hideThralls();
		hideRandomEvents = config.hideRandomEvents();

		hideAttackers = config.hideAttackers();

		hideProjectiles = config.hideProjectiles();
	}

	@VisibleForTesting
	boolean shouldDraw(Renderable renderable, boolean drawingUI)
	{
		if (renderable instanceof Player)
		{
			Player player = (Player) renderable;
			Player local = client.getLocalPlayer();

			if (player.getName() == null)
			{
				// player.isFriend() and player.isFriendsChatMember() npe when the player has a null name
				return true;
			}

			// Allow hiding local self in pvp, which is an established meta.
			// It is more advantageous than renderself due to being able to still render local player 2d
			if (player == local)
			{
				return !(drawingUI ? hideLocalPlayer2D : hideLocalPlayer);
			}

			if (hideAttackers && player.getInteracting() == local)
			{
				return false; // hide
			}

			if (partyService.isInParty() && partyService.getMemberByDisplayName(player.getName()) != null)
			{
				return !hidePartyMembers;
			}
			if (player.isFriend())
			{
				return !hideFriends;
			}
			if (player.isFriendsChatMember())
			{
				return !hideFriendsChatMembers;
			}
			if (player.isClanMember())
			{
				return !hideClanMembers;
			}
			if (client.getIgnoreContainer().findByName(player.getName()) != null)
			{
				return !hideIgnoredPlayers;
			}

			return !(drawingUI ? hideOthers2D : hideOthers);
		}
		else if (renderable instanceof NPC)
		{
			NPC npc = (NPC) renderable;

			if (npc.getComposition().isFollower() && npc != client.getFollower())
			{
				return !hidePets;
			}

			// dead npcs can also be interacting so prioritize it over the interacting check
			if (npcUtil.isDying(npc) && hideDeadNpcs)
			{
				return false;
			}

			if (hidePartyKilledNpcs && isHiddenByParty(npc))
			{
				return false;
			}

			if (npc.getInteracting() == client.getLocalPlayer())
			{
				boolean b = hideAttackers;
				// Kludge to make hide attackers only affect 2d or 3d if the 2d or 3d hide is on
				// This allows hiding 2d for all npcs, including attackers.
				if (hideNPCs2D || hideNPCs)
				{
					b &= drawingUI ? hideNPCs2D : hideNPCs;
				}
				return !b;
			}

			if (THRALL_IDS.contains(npc.getId()))
			{
				return !hideThralls;
			}

			if (RANDOM_EVENT_NPC_IDS.contains(npc.getId()))
			{
				return !hideRandomEvents;
			}

			return !(drawingUI ? hideNPCs2D : hideNPCs);
		}
		else if (renderable instanceof Projectile)
		{
			return !hideProjectiles;
		}
		else if (renderable instanceof GraphicsObject)
		{
			if (!hideDeadNpcs && !(hidePartyKilledNpcs && partyService.isInParty()))
			{
				return true;
			}

			switch (((GraphicsObject) renderable).getId())
			{
				case SpotanimID.TOB_NYLOCAS_DEATH_MELEE_STANDARD:
				case SpotanimID.TOB_NYLOCAS_DEATH_RANGED_STANDARD:
				case SpotanimID.TOB_NYLOCAS_DEATH_MAGIC_STANDARD:
				case SpotanimID.TOB_NYLOCAS_DEATH_MELEE_DETONATE:
				case SpotanimID.TOB_NYLOCAS_DEATH_RANGED_DETONATE:
				case SpotanimID.TOB_NYLOCAS_DEATH_MAGIC_DETONATE:
					return false;
				default:
					return true;
			}
		}
		else if (renderable instanceof Scene)
		{
			if (!hideBoats)
			{
				return true;
			}

			Scene scene = (Scene) renderable;
			WorldEntity we = client.getTopLevelWorldView().worldEntities().byIndex(scene.getWorldViewId());
			if (we.getOwnerType() == WorldEntity.OWNER_TYPE_OTHER_PLAYER)
			{
				return false;
			}

			return true;
		}

		return true;
	}
}
