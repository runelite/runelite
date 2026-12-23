package net.runelite.client.plugins.interfacestyles;

import com.google.inject.Guice;
import com.google.inject.Inject;
import com.google.inject.testing.fieldbinder.Bind;
import com.google.inject.testing.fieldbinder.BoundFieldModule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.events.MenuOpened;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.menus.TestMenuEntry;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class InterfaceStylesPluginTest
{
	// InterfaceStylesPlugin's menu height calculation: 15px per entry plus header and border.
	private static final int MENU_ENTRY_HEIGHT = 15;
	private static final int MENU_CHROME_HEIGHT = 22;

	@Mock
	@Bind
	private Client client;

	@Mock
	@Bind
	private ClientThread clientThread;

	@Mock
	@Bind
	private InterfaceStylesConfig config;

	@Mock
	@Bind
	private SpriteManager spriteManager;

	@Inject
	private InterfaceStylesPlugin plugin;

	@Before
	public void before()
	{
		Guice.createInjector(BoundFieldModule.of(this)).injectMembers(this);
	}

	private static MenuOpened menuOpened(MenuEntry... entries)
	{
		MenuOpened event = new MenuOpened();
		event.setMenuEntries(entries);
		return event;
	}

	private static MenuEntry nonPlayerEntry(MenuAction type, String option, String target)
	{
		TestMenuEntry entry = new TestMenuEntry();
		entry.setType(type);
		entry.setOption(option);
		entry.setTarget(target);
		return entry;
	}

	private static MenuEntry playerTestEntry(Player player, MenuAction type, String option, String target)
	{
		TestMenuEntry entry = new TestMenuEntry();
		entry.setActor(player);
		entry.setType(type);
		entry.setOption(option);
		entry.setTarget(target);
		return entry;
	}

	private static MenuEntry[] menuOfSize(int size, MenuEntry... specialEntries)
	{
		MenuEntry[] entries = new MenuEntry[size];
		Arrays.fill(entries, nonPlayerEntry(MenuAction.CC_OP, "Select", "Widget"));
		System.arraycopy(specialEntries, 0, entries, 0, specialEntries.length);
		return entries;
	}

	private static final class PlayerOption
	{
		final MenuEntry entry;
		final List<MenuEntry> subEntries = new ArrayList<>();

		PlayerOption(Player player, MenuAction type, String option, String target, boolean deprioritized)
		{
			Menu submenu = mock(Menu.class);
			when(submenu.createMenuEntry(anyInt())).thenAnswer(invocation ->
			{
				TestMenuEntry subEntry = new TestMenuEntry();
				subEntries.add(subEntry);
				return subEntry;
			});

			entry = mock(MenuEntry.class);
			when(entry.getPlayer()).thenReturn(player);
			when(entry.getType()).thenReturn(type);
			when(entry.getOption()).thenReturn(option);
			when(entry.getTarget()).thenReturn(target);
			when(entry.getIdentifier()).thenReturn(17);
			when(entry.getParam0()).thenReturn(2);
			when(entry.getParam1()).thenReturn(3);
			when(entry.getWorldViewId()).thenReturn(4);
			when(entry.isDeprioritized()).thenReturn(deprioritized);
			when(entry.setOption(anyString())).thenReturn(entry);
			when(entry.setType(any(MenuAction.class))).thenReturn(entry);
			when(entry.setDeprioritized(anyBoolean())).thenReturn(entry);
			when(entry.createSubMenu()).thenReturn(submenu);
		}
	}

	@Test
	public void testDisabledConfigLeavesLongMenuUntouched()
	{
		when(config.condensePlayerOptions()).thenReturn(false);
		Player player = mock(Player.class);
		MenuEntry[] entries = menuOfSize(10,
			playerTestEntry(player, MenuAction.PLAYER_FIRST_OPTION, "Follow", "Alice"));

		plugin.onMenuOpened(menuOpened(entries));

		verify(client, never()).setMenuEntries(any(MenuEntry[].class));
	}

	@Test
	public void testMenuThatFitsIsNotCondensed()
	{
		when(config.condensePlayerOptions()).thenReturn(true);
		Player player = mock(Player.class);
		MenuEntry[] entries = menuOfSize(10,
			playerTestEntry(player, MenuAction.PLAYER_FIRST_OPTION, "Follow", "Alice"));
		when(client.getCanvasHeight()).thenReturn(10 * MENU_ENTRY_HEIGHT + MENU_CHROME_HEIGHT);

		plugin.onMenuOpened(menuOpened(entries));

		verify(client, never()).setMenuEntries(any(MenuEntry[].class));
	}

	@Test
	public void testLongMenuWithPlayerOptionsIsCondensed()
	{
		when(config.condensePlayerOptions()).thenReturn(true);
		when(client.getCanvasHeight()).thenReturn(10 * MENU_ENTRY_HEIGHT + MENU_CHROME_HEIGHT - 1);

		Player alice = mock(Player.class);
		Player bob = mock(Player.class);
		MenuEntry npc = nonPlayerEntry(MenuAction.NPC_FIRST_OPTION, "Attack", "Goblin");
		PlayerOption follow = new PlayerOption(alice, MenuAction.PLAYER_FIRST_OPTION, "Follow", "Alice", false);
		PlayerOption trade = new PlayerOption(alice, MenuAction.PLAYER_SECOND_OPTION, "Trade with", "Alice", false);
		MenuEntry walk = playerTestEntry(alice, MenuAction.WALK, "Walk here", "Alice");
		PlayerOption bobTrade = new PlayerOption(bob, MenuAction.PLAYER_FIRST_OPTION, "Trade with", "Bob", false);
		MenuEntry[] entries = menuOfSize(10, npc, follow.entry, trade.entry, walk, bobTrade.entry);

		plugin.onMenuOpened(menuOpened(entries));

		ArgumentCaptor<MenuEntry[]> captor = ArgumentCaptor.forClass(MenuEntry[].class);
		verify(client).setMenuEntries(captor.capture());
		MenuEntry[] result = captor.getValue();
		assertEquals(9, result.length);
		assertSame(npc, result[0]);
		assertSame(follow.entry, result[1]);
		assertSame(walk, result[2]);
		assertSame(bobTrade.entry, result[3]);
		assertEquals("Select", result[4].getOption());

		verify(follow.entry).setOption("");
		verify(follow.entry).setType(MenuAction.RUNELITE_PLAYER);
		verify(follow.entry).setDeprioritized(false);
		verify(trade.entry, never()).createSubMenu();
		verify(bobTrade.entry).createSubMenu();

		assertEquals(2, follow.subEntries.size());
		MenuEntry followSubEntry = follow.subEntries.get(0);
		assertEquals("Follow", followSubEntry.getOption());
		assertEquals("Alice", followSubEntry.getTarget());
		assertEquals(MenuAction.PLAYER_FIRST_OPTION, followSubEntry.getType());
		assertEquals(17, followSubEntry.getIdentifier());
		assertEquals(2, followSubEntry.getParam0());
		assertEquals(3, followSubEntry.getParam1());
		assertEquals(4, followSubEntry.getWorldViewId());
		assertEquals("Trade with", follow.subEntries.get(1).getOption());

		assertEquals(1, bobTrade.subEntries.size());
		assertEquals("Trade with", bobTrade.subEntries.get(0).getOption());
	}

	@Test
	public void testDeprioritizedOptionStaysDeprioritizedInSubmenu()
	{
		when(config.condensePlayerOptions()).thenReturn(true);
		when(client.getCanvasHeight()).thenReturn(50);

		Player player = mock(Player.class);
		PlayerOption option = new PlayerOption(player, MenuAction.PLAYER_FIRST_OPTION, "Follow", "Alice", true);
		MenuEntry[] entries = menuOfSize(10, option.entry);

		plugin.onMenuOpened(menuOpened(entries));

		ArgumentCaptor<MenuEntry[]> captor = ArgumentCaptor.forClass(MenuEntry[].class);
		verify(client).setMenuEntries(captor.capture());
		assertEquals(1, option.subEntries.size());
		assertTrue(option.subEntries.get(0).isDeprioritized());
	}

	@Test
	public void testLongMenuWithoutPlayerOptionsIsNotCondensed()
	{
		when(config.condensePlayerOptions()).thenReturn(true);
		when(client.getCanvasHeight()).thenReturn(50);
		MenuEntry[] entries = menuOfSize(10);

		plugin.onMenuOpened(menuOpened(entries));

		verify(client, never()).setMenuEntries(any(MenuEntry[].class));
	}

	@Test
	public void testExcludedPlayerOptionsAreNotCondensed()
	{
		when(config.condensePlayerOptions()).thenReturn(true);
		when(client.getCanvasHeight()).thenReturn(50);

		Player player = mock(Player.class);
		MenuEntry walk = playerTestEntry(player, MenuAction.WALK, "Walk here", "Alice");
		MenuEntry itemUse = playerTestEntry(player, MenuAction.ITEM_USE_ON_PLAYER, "Use", "Alice");
		MenuEntry widgetTarget = playerTestEntry(player, MenuAction.WIDGET_TARGET_ON_PLAYER, "Use", "Alice");
		MenuEntry[] entries = menuOfSize(10, walk, itemUse, widgetTarget);

		plugin.onMenuOpened(menuOpened(entries));

		verify(client, never()).setMenuEntries(any(MenuEntry[].class));
	}
}
