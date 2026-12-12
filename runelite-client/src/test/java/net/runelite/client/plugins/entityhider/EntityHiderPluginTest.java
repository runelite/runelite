/*
 * Copyright (c) 2022, Adam <Adam@sigterm.info>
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
package net.runelite.client.plugins.entityhider;

import com.google.inject.Guice;
import com.google.inject.testing.fieldbinder.Bind;
import com.google.inject.testing.fieldbinder.BoundFieldModule;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Hitsplat;
import net.runelite.api.Ignore;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.NameableContainer;
import net.runelite.api.Player;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.callback.RenderCallbackManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.NPCManager;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.WSClient;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.class)
public class EntityHiderPluginTest
{
	@Inject
	EntityHiderPlugin plugin;

	@Mock
	@Bind
	Client client;

	@Mock
	@Bind
	EntityHiderConfig config;

	@Mock
	@Bind
	RenderCallbackManager renderCallbackManager;

	@Mock
	@Bind
	NPCManager npcManager;

	@Mock
	@Bind
	ClientThread clientThread;

	@Mock
	@Bind
	WSClient wsClient;

	@Mock
	@Bind
	PartyService partyService;

	@Mock
	NameableContainer<Ignore> ignoreNameableContainer;

	@Before
	public void before()
	{
		Guice.createInjector(BoundFieldModule.of(this)).injectMembers(this);

		when(client.getIgnoreContainer()).thenReturn(ignoreNameableContainer);
	}

	@Test
	public void testHideFriendsPositive()
	{
		when(config.hideOthers()).thenReturn(true);
		when(config.hideFriends()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		Player player = mock(Player.class);
		when(player.getName()).thenReturn("Adam");
		when(player.isFriend()).thenReturn(true);

		assertFalse(plugin.shouldDraw(player, false));

		player = mock(Player.class);
		when(player.getName()).thenReturn("Adam");
		when(player.isFriend()).thenReturn(false);

		assertFalse(plugin.shouldDraw(player, false));
	}

	@Test
	public void testHideFriendsNegative()
	{
		when(config.hideOthers()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		Player player = mock(Player.class);
		when(player.getName()).thenReturn("Adam");
		when(player.isFriend()).thenReturn(false);

		assertFalse(plugin.shouldDraw(player, false));

		player = mock(Player.class);
		when(player.getName()).thenReturn("Adam");
		when(player.isFriend()).thenReturn(true);

		assertTrue(plugin.shouldDraw(player, false));
	}

	@Test
	public void testHideClansPositivie()
	{
		when(config.hideOthers()).thenReturn(true);
		when(config.hideFriendsChatMembers()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		Player player = mock(Player.class);
		when(player.getName()).thenReturn("Adam");
		when(player.isFriendsChatMember()).thenReturn(true);

		assertFalse(plugin.shouldDraw(player, false));

		player = mock(Player.class);
		when(player.getName()).thenReturn("Adam");
		when(player.isFriendsChatMember()).thenReturn(false);

		assertFalse(plugin.shouldDraw(player, false));
	}

	@Test
	public void testHideClansNegative()
	{
		when(config.hideOthers()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		Player player = mock(Player.class);
		when(player.getName()).thenReturn("Adam");
		when(player.isFriendsChatMember()).thenReturn(false);

		assertFalse(plugin.shouldDraw(player, false));

		player = mock(Player.class);
		when(player.getName()).thenReturn("Adam");
		when(player.isFriendsChatMember()).thenReturn(true);

		assertTrue(plugin.shouldDraw(player, false));
	}

	//	hidenpc hideattacker hidden?
	//	t       t            t iif attacker would be hidden
	//	t       f            f
	//	f       t            t
	//	f       f            f
	@Test
	public void testHideAndAttacker()
	{
		when(config.hideNPCs2D()).thenReturn(true);
		when(config.hideAttackers()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		NPCComposition composition = mock(NPCComposition.class);

		NPC npc = mock(NPC.class);
		when(npc.getComposition()).thenReturn(composition);

		Player player = mock(Player.class);
		when(client.getLocalPlayer()).thenReturn(player);

		when(npc.getInteracting()).thenReturn(player);

		assertFalse(plugin.shouldDraw(npc, true));
		assertTrue(plugin.shouldDraw(npc, false));
	}

	@Test
	public void testHideAndNoAttacker()
	{
		when(config.hideNPCs2D()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		NPCComposition composition = mock(NPCComposition.class);

		NPC npc = mock(NPC.class);
		when(npc.getComposition()).thenReturn(composition);

		Player player = mock(Player.class);
		when(client.getLocalPlayer()).thenReturn(player);

		when(npc.getInteracting()).thenReturn(player);

		assertTrue(plugin.shouldDraw(npc, true));
		assertTrue(plugin.shouldDraw(npc, false));
	}

	@Test
	public void testHideAttacker()
	{
		when(config.hideAttackers()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		NPCComposition composition = mock(NPCComposition.class);

		NPC npc = mock(NPC.class);
		when(npc.getComposition()).thenReturn(composition);

		Player player = mock(Player.class);
		when(client.getLocalPlayer()).thenReturn(player);

		when(npc.getInteracting()).thenReturn(player);

		assertFalse(plugin.shouldDraw(npc, true));
		assertFalse(plugin.shouldDraw(npc, false));
	}

	@Test
	public void testHidePartyMembersPositive()
	{
		when(config.hidePartyMembers()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		Player player = mock(Player.class);
		when(player.getName()).thenReturn("test player");

		PartyMember partyMember = mock(PartyMember.class);
		when(partyService.isInParty()).thenReturn(true);
		when(partyService.getMemberByDisplayName(eq("test player"))).thenReturn(partyMember);

		assertFalse(plugin.shouldDraw(player, true));
		assertFalse(plugin.shouldDraw(player, false));
	}

	@Test
	public void testHidePartyMembersNegative()
	{
		when(config.hidePartyMembers()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		Player player = mock(Player.class);
		when(player.getName()).thenReturn("test player");

		when(partyService.isInParty()).thenReturn(true);
		when(partyService.getMemberByDisplayName("test player")).thenReturn(null);

		assertTrue(plugin.shouldDraw(player, true));
		assertTrue(plugin.shouldDraw(player, false));
	}

	@Test
	public void testEstimateDamage()
	{
		// accurate/aggressive/defensive melee and ranged: 4 xp per damage
		assertEquals(12, EntityHiderPlugin.estimateDamage(0, 48, 0, 0, 0, 16));
		assertEquals(3, EntityHiderPlugin.estimateDamage(0, 0, 0, 12, 0, 3));
		// longrange splits ranged and defence
		assertEquals(10, EntityHiderPlugin.estimateDamage(0, 0, 20, 20, 0, 13));
		// powered staff: 2 magic xp per damage
		assertEquals(11, EntityHiderPlugin.estimateDamage(0, 0, 0, 0, 22, 15));

		// no xp
		assertEquals(0, EntityHiderPlugin.estimateDamage(0, 0, 0, 0, 0, 0));
		// ice barrage, 52 base xp
		assertEquals(0, EntityHiderPlugin.estimateDamage(0, 0, 0, 0, 52 + 2 * 20, 26));
		// splash
		assertEquals(0, EntityHiderPlugin.estimateDamage(0, 0, 0, 0, 52, 0));
		// defensive casting
		assertEquals(0, EntityHiderPlugin.estimateDamage(0, 0, 10, 0, 13, 13));
		// xp modifier on the npc
		assertEquals(0, EntityHiderPlugin.estimateDamage(0, 55, 0, 0, 0, 18));
		// combat xp without hitpoints xp
		assertEquals(0, EntityHiderPlugin.estimateDamage(0, 40, 0, 0, 0, 0));
	}

	@Test
	public void testNylocasHp()
	{
		assertEquals(8, EntityHiderPlugin.nylocasHp(false, 1));
		assertEquals(8, EntityHiderPlugin.nylocasHp(false, 3));
		assertEquals(9, EntityHiderPlugin.nylocasHp(false, 4));
		assertEquals(11, EntityHiderPlugin.nylocasHp(false, 5));
		assertEquals(16, EntityHiderPlugin.nylocasHp(true, 3));
		assertEquals(19, EntityHiderPlugin.nylocasHp(true, 4));
		assertEquals(22, EntityHiderPlugin.nylocasHp(true, 5));
	}

	@Test
	public void testMaxRemainingHp()
	{
		assertEquals(11, EntityHiderPlugin.maxRemainingHp(11, -1, -1));
		assertEquals(11, EntityHiderPlugin.maxRemainingHp(11, 30, 30));
		assertEquals(0, EntityHiderPlugin.maxRemainingHp(11, 0, 30));
		// 4/11 and 5/11 hp show as 11/30 and 14/30
		assertEquals(4, EntityHiderPlugin.maxRemainingHp(11, 11, 30));
		assertEquals(5, EntityHiderPlugin.maxRemainingHp(11, 14, 30));
	}

	@Test
	public void testPartyKill()
	{
		when(config.hidePartyKilledNpcs()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		NPC npc = mockNpc(500, 50);

		plugin.queueDamage(npc, 30);
		assertTrue(plugin.shouldDraw(npc, false));

		// own hitsplat for the queued hit lands
		plugin.onHitsplatApplied(hitsplat(npc, 30));
		assertTrue(plugin.shouldDraw(npc, false));

		plugin.queueDamage(npc, 20);
		assertFalse(plugin.shouldDraw(npc, false));
		assertFalse(plugin.shouldDraw(npc, true));
	}

	@Test
	public void testPartyKillUnhidesLiveNpc()
	{
		when(config.hidePartyKilledNpcs()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		NPC npc = mockNpc(500, 10);
		plugin.queueDamage(npc, 10);
		assertFalse(plugin.shouldDraw(npc, false));

		when(npc.getHealthRatio()).thenReturn(5);
		for (int i = 0; i < 5; i++)
		{
			plugin.onGameTick(new GameTick());
			assertFalse(plugin.shouldDraw(npc, false));
		}
		plugin.onGameTick(new GameTick());
		assertTrue(plugin.shouldDraw(npc, false));
	}

	@Test
	public void testPartyKillStaysHiddenWhenDead()
	{
		when(config.hidePartyKilledNpcs()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		NPC npc = mockNpc(500, 10);
		plugin.queueDamage(npc, 10);

		when(npc.getHealthRatio()).thenReturn(0);
		for (int i = 0; i < 10; i++)
		{
			plugin.onGameTick(new GameTick());
		}
		assertFalse(plugin.shouldDraw(npc, false));
	}

	@Test
	public void testPartyKillUnknownHp()
	{
		when(config.hidePartyKilledNpcs()).thenReturn(true);

		ConfigChanged configChanged = new ConfigChanged();
		configChanged.setGroup(EntityHiderConfig.GROUP);
		plugin.onConfigChanged(configChanged);

		NPC npc = mockNpc(500, null);
		plugin.queueDamage(npc, 1000);
		assertTrue(plugin.shouldDraw(npc, false));
	}

	private NPC mockNpc(int id, Integer hp)
	{
		NPC npc = mock(NPC.class);
		when(npc.getId()).thenReturn(id);
		when(npc.getComposition()).thenReturn(mock(NPCComposition.class));
		lenient().when(npc.getHealthRatio()).thenReturn(-1);
		when(npcManager.getHealth(id)).thenReturn(hp);
		return npc;
	}

	private static HitsplatApplied hitsplat(NPC npc, int amount)
	{
		Hitsplat hitsplat = mock(Hitsplat.class);
		when(hitsplat.getAmount()).thenReturn(amount);
		HitsplatApplied event = new HitsplatApplied();
		event.setActor(npc);
		event.setHitsplat(hitsplat);
		return event;
	}
}
