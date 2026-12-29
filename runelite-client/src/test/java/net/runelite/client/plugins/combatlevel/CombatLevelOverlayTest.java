/*
 * Copyright (c) 2020, Adam <Adam@sigterm.info>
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
package net.runelite.client.plugins.combatlevel;

import com.google.inject.Guice;
import com.google.inject.Inject;
import com.google.inject.testing.fieldbinder.Bind;
import com.google.inject.testing.fieldbinder.BoundFieldModule;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.class)
public class CombatLevelOverlayTest
{
	@Mock
	@Bind
	private Client client;

	@Mock
	@Bind
	private CombatLevelConfig combatLevelConfig;

	@Mock
	@Bind
	private TooltipManager tooltipManager;

	@Inject
	private CombatLevelOverlay combatLevelOverlay;

	@Before
	public void before()
	{
		Guice.createInjector(BoundFieldModule.of(this)).injectMembers(this);
	}

	@Test
	public void testGetLevelsUntilTooltip()
	{
		when(client.getRealSkillLevel(Skill.ATTACK)).thenReturn(60);
		when(client.getRealSkillLevel(Skill.STRENGTH)).thenReturn(70);
		when(client.getRealSkillLevel(Skill.DEFENCE)).thenReturn(60);
		when(client.getRealSkillLevel(Skill.HITPOINTS)).thenReturn(65);
		when(client.getRealSkillLevel(Skill.MAGIC)).thenReturn(65);
		when(client.getRealSkillLevel(Skill.RANGED)).thenReturn(68);
		when(client.getRealSkillLevel(Skill.PRAYER)).thenReturn(45);

		assertEquals("<col=ff981f>Next combat level:</br></col>4 Attack/Strength</br>4 Defence/Hitpoints</br>22 Ranged</br>25 Magic</br>7 Prayer", combatLevelOverlay.getLevelsUntilTooltip());
	}

	@Test
	public void testGetLevelsUntilTooltipUnreachable()
	{
		when(client.getRealSkillLevel(Skill.ATTACK)).thenReturn(99);
		when(client.getRealSkillLevel(Skill.STRENGTH)).thenReturn(99);
		when(client.getRealSkillLevel(Skill.DEFENCE)).thenReturn(90);
		when(client.getRealSkillLevel(Skill.HITPOINTS)).thenReturn(90);
		when(client.getRealSkillLevel(Skill.MAGIC)).thenReturn(90);
		when(client.getRealSkillLevel(Skill.RANGED)).thenReturn(98);
		when(client.getRealSkillLevel(Skill.PRAYER)).thenReturn(90);

		// magic and ranged would both need to reach 134, so they are omitted
		assertEquals("<col=ff981f>Next combat level:</br></col>2 Defence/Hitpoints</br>4 Prayer", combatLevelOverlay.getLevelsUntilTooltip());
	}

	@Test
	public void testGetLevelsUntilTooltipNoSingleSkill()
	{
		when(client.getRealSkillLevel(Skill.ATTACK)).thenReturn(99);
		when(client.getRealSkillLevel(Skill.STRENGTH)).thenReturn(98);
		when(client.getRealSkillLevel(Skill.DEFENCE)).thenReturn(99);
		when(client.getRealSkillLevel(Skill.HITPOINTS)).thenReturn(98);
		when(client.getRealSkillLevel(Skill.MAGIC)).thenReturn(99);
		when(client.getRealSkillLevel(Skill.RANGED)).thenReturn(99);
		when(client.getRealSkillLevel(Skill.PRAYER)).thenReturn(97);

		// combat level 125, but maxing any one skill (or melee/defence pair) alone does not reach 126
		assertEquals("No single skill can advance your combat level, train multiple skills", combatLevelOverlay.getLevelsUntilTooltip());
	}

	@Test
	public void testGetLevelsUntilTooltipPrayerMaxed()
	{
		when(client.getRealSkillLevel(Skill.ATTACK)).thenReturn(80);
		when(client.getRealSkillLevel(Skill.STRENGTH)).thenReturn(80);
		when(client.getRealSkillLevel(Skill.DEFENCE)).thenReturn(80);
		when(client.getRealSkillLevel(Skill.HITPOINTS)).thenReturn(80);
		when(client.getRealSkillLevel(Skill.MAGIC)).thenReturn(1);
		when(client.getRealSkillLevel(Skill.RANGED)).thenReturn(1);
		when(client.getRealSkillLevel(Skill.PRAYER)).thenReturn(99);

		// prayer is omitted, so the last line must not have a trailing line break
		assertEquals("<col=ff981f>Next combat level:</br></col>3 Attack/Strength</br>3 Defence/Hitpoints", combatLevelOverlay.getLevelsUntilTooltip());
	}
}
