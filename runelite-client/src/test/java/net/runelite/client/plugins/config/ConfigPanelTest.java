/*
 * Copyright (c) 2026, cook0001 <79376116+cook0001@users.noreply.github.com>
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
package net.runelite.client.plugins.config;

import com.google.gson.Gson;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.testing.fieldbinder.Bind;
import com.google.inject.testing.fieldbinder.BoundFieldModule;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Named;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.client.RuneLite;
import net.runelite.client.account.SessionManager;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigClient;
import net.runelite.client.config.ConfigDescriptor;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.ModifierlessKeybind;
import net.runelite.client.config.Notification;
import net.runelite.client.config.ProfileManager;
import net.runelite.client.config.Range;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.config.Units;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.components.ColorJButton;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ConfigPanelTest
{
	private static final String GROUP = "configpaneltest";

	public enum SoundOption
	{
		DEFAULT,
		CUSTOM,
		MUTED
	}

	@ConfigGroup(GROUP)
	public interface PanelTestConfig extends Config
	{
		@ConfigSection(
			name = "Collapsed Section",
			description = "",
			position = 0,
			closedByDefault = true
		)
		String collapsedSection = "collapsedSection";

		@ConfigItem(
			keyName = "flag",
			name = "Flag",
			description = ""
		)
		default boolean flag()
		{
			return false;
		}

		@Range(min = 1, max = 10)
		@Units("px")
		@ConfigItem(
			keyName = "count",
			name = "Count",
			description = ""
		)
		default int count()
		{
			return 5;
		}

		@ConfigItem(
			keyName = "collapsedFlag",
			name = "Collapsed Flag",
			description = "",
			section = collapsedSection
		)
		default boolean collapsedFlag()
		{
			return false;
		}

		@ConfigItem(
			keyName = "ratio",
			name = "Ratio",
			description = ""
		)
		default double ratio()
		{
			return 1.5;
		}

		@ConfigItem(
			keyName = "text",
			name = "Text",
			description = ""
		)
		default String text()
		{
			return "initial";
		}

		@ConfigItem(
			keyName = "secretText",
			name = "Secret Text",
			description = "",
			secret = true
		)
		default String secretText()
		{
			return "hidden";
		}

		@ConfigItem(
			keyName = "color",
			name = "Color",
			description = ""
		)
		default Color color()
		{
			return Color.RED;
		}

		@Alpha
		@ConfigItem(
			keyName = "alphaColor",
			name = "Alpha Color",
			description = ""
		)
		default Color alphaColor()
		{
			return new Color(0x11, 0x22, 0x33, 0x80);
		}

		@ConfigItem(
			keyName = "size",
			name = "Size",
			description = ""
		)
		default Dimension size()
		{
			return new Dimension(800, 600);
		}

		@ConfigItem(
			keyName = "sound",
			name = "Sound",
			description = ""
		)
		default SoundOption sound()
		{
			return SoundOption.DEFAULT;
		}

		@ConfigItem(
			keyName = "warnedSound",
			name = "Warned Sound",
			description = "",
			warning = "Are you sure?"
		)
		default SoundOption warnedSound()
		{
			return SoundOption.DEFAULT;
		}

		@ConfigItem(
			keyName = "keybind",
			name = "Keybind",
			description = ""
		)
		default Keybind keybind()
		{
			return Keybind.NOT_SET;
		}

		@ConfigItem(
			keyName = "modifierlessKeybind",
			name = "Modifierless Keybind",
			description = ""
		)
		default ModifierlessKeybind modifierlessKeybind()
		{
			return new ModifierlessKeybind(KeyEvent.VK_A, 0);
		}

		@ConfigItem(
			keyName = "notify",
			name = "Notify",
			description = ""
		)
		default Notification notifySetting()
		{
			return Notification.OFF;
		}

		@ConfigItem(
			keyName = "soundSet",
			name = "Sound Set",
			description = ""
		)
		default Set<SoundOption> soundSet()
		{
			return EnumSet.of(SoundOption.DEFAULT);
		}

		@ConfigItem(
			keyName = "hiddenKey",
			name = "Hidden Key",
			description = "",
			hidden = true
		)
		default String hiddenKey()
		{
			return "secret";
		}
	}

	@Bind
	EventBus eventBus = new EventBus();

	@Bind
	Gson gson = RuneLiteAPI.GSON;

	@Mock
	@Bind
	ScheduledExecutorService executor;

	@Mock
	@Bind
	RuneLiteConfig runeliteConfig;

	@Bind
	@Named("sessionfile")
	File sessionfile = RuneLite.DEFAULT_SESSION_FILE;

	@Bind
	@Named("profile")
	@Nullable
	String profile;

	@Bind
	@Named("safeMode")
	boolean safeMode;

	@Mock
	@Bind
	Client client;

	@Mock
	@Bind
	ConfigClient configClient;

	@Mock
	@Bind
	SessionManager sessionManager;

	@Mock
	@Bind
	ProfileManager profileManager;

	@Mock
	@Bind
	PluginListPanel pluginListPanel;

	@Mock
	@Bind
	PluginManager pluginManager;

	@Mock
	@Bind
	ExternalPluginManager externalPluginManager;

	@Mock
	@Bind
	ColorPickerManager colorPickerManager;

	@Mock
	@Bind
	NotificationPanel notificationPanel;

	@Mock
	@Bind
	FontPanel fontPanel;

	@Inject
	ConfigManager configManager;

	@Inject
	ConfigPanel configPanel;

	private Injector previousInjector;

	@Before
	public void before() throws Exception
	{
		previousInjector = RuneLite.getInjector();
		Injector injector = Guice.createInjector(BoundFieldModule.of(this));
		RuneLite.setInjector(injector);
		injector.injectMembers(this);

		ProfileManager.Lock lock = mock(ProfileManager.Lock.class);
		when(lock.createProfile(anyString())).thenAnswer(a -> mockProfile(System.nanoTime(), a.getArgument(0)));
		when(lock.createProfile(anyString(), anyLong())).thenAnswer(a -> mockProfile(a.getArgument(1), a.getArgument(0)));
		when(profileManager.lock()).thenReturn(lock);

		configManager.load();

		PanelTestConfig config = configManager.getConfig(PanelTestConfig.class);
		configManager.setDefaultConfiguration(config, false);
		ConfigDescriptor cd = configManager.getConfigDescriptor(config);
		PluginConfigurationDescriptor pcd = new PluginConfigurationDescriptor("Test Plugin", "Test", new String[0], config, cd);

		SwingUtilities.invokeAndWait(() -> configPanel.init(pcd));
		eventBus.register(configPanel);
	}

	@After
	public void after()
	{
		eventBus.unregister(configPanel);
		RuneLite.setInjector(previousInjector);
	}

	@Test
	public void testComboBoxRevertedFromConfigChangedHandler() throws Exception
	{
		AtomicInteger events = new AtomicInteger();
		Object plugin = new Object()
		{
			@Subscribe
			public void onConfigChanged(ConfigChanged event)
			{
				if (GROUP.equals(event.getGroup()) && "sound".equals(event.getKey()))
				{
					events.incrementAndGet();
					if (SoundOption.CUSTOM.name().equals(event.getNewValue()))
					{
						configManager.setConfiguration(GROUP, "sound", SoundOption.DEFAULT);
					}
				}
			}
		};
		eventBus.register(plugin);

		JComboBox<?> combo = findControl("Sound", JComboBox.class);
		assertEquals(SoundOption.DEFAULT, combo.getSelectedItem());

		SwingUtilities.invokeAndWait(() -> combo.setSelectedItem(SoundOption.CUSTOM));
		flushEdt();

		assertEquals(SoundOption.DEFAULT, combo.getSelectedItem());
		assertEquals("Default", combo.getToolTipText());
		assertEquals(SoundOption.DEFAULT.name(), configManager.getConfiguration(GROUP, "sound"));
		// Expect exactly two events: DEFAULT -> CUSTOM, then CUSTOM -> DEFAULT (no feedback loop)
		assertEquals(2, events.get());

		// Selecting CUSTOM again should still trigger a new selection change
		SwingUtilities.invokeAndWait(() -> combo.setSelectedItem(SoundOption.CUSTOM));
		flushEdt();

		assertEquals(SoundOption.DEFAULT, combo.getSelectedItem());
		assertEquals(4, events.get());

		eventBus.unregister(plugin);
	}

	@Test
	public void testAllControlTypesUpdateOnConfigChanged() throws Exception
	{
		JCheckBox checkbox = findControl("Flag", JCheckBox.class);
		configManager.setConfiguration(GROUP, "flag", true);
		flushEdt();
		assertTrue(checkbox.isSelected());

		JSpinner intSpinner = findControl("Count", JSpinner.class);
		JFormattedTextField intField = ((JSpinner.DefaultEditor) intSpinner.getEditor()).getTextField();
		configManager.setConfiguration(GROUP, "count", 8);
		flushEdt();
		assertEquals(8, intSpinner.getValue());
		assertEquals("8px", intField.getText());
		// Out-of-range value should be constrained to @Range
		configManager.setConfiguration(GROUP, "count", 99);
		flushEdt();
		assertEquals(10, intSpinner.getValue());
		assertEquals("10px", intField.getText());

		JCheckBox collapsedCheck = findControl("Collapsed Flag", JCheckBox.class);
		assertFalse(collapsedCheck.isSelected());
		configManager.setConfiguration(GROUP, "collapsedFlag", true);
		flushEdt();
		assertTrue(collapsedCheck.isSelected());

		JSpinner doubleSpinner = findControl("Ratio", JSpinner.class);
		configManager.setConfiguration(GROUP, "ratio", 2.75);
		flushEdt();
		assertEquals(2.75, doubleSpinner.getValue());

		JTextArea textArea = findControl("Text", JTextArea.class);
		configManager.setConfiguration(GROUP, "text", "updated");
		flushEdt();
		assertEquals("updated", textArea.getText());
		configManager.unsetConfiguration(GROUP, "text");
		flushEdt();
		assertEquals("", textArea.getText());

		JPasswordField passwordField = findControl("Secret Text", JPasswordField.class);
		configManager.setConfiguration(GROUP, "secretText", "newsecret");
		flushEdt();
		assertEquals("newsecret", new String(passwordField.getPassword()));

		ColorJButton colorBtn = findControl("Color", ColorJButton.class);
		configManager.setConfiguration(GROUP, "color", Color.BLUE);
		flushEdt();
		assertEquals(Color.BLUE, colorBtn.getColor());
		assertEquals("#0000FF", colorBtn.getText());
		configManager.unsetConfiguration(GROUP, "color");
		flushEdt();
		assertEquals(Color.BLACK, colorBtn.getColor());
		assertEquals("Pick a color", colorBtn.getText());

		ColorJButton alphaColorBtn = findControl("Alpha Color", ColorJButton.class);
		Color translucent = new Color(0x10, 0x20, 0x30, 0x40);
		configManager.setConfiguration(GROUP, "alphaColor", translucent);
		flushEdt();
		assertEquals(translucent, alphaColorBtn.getColor());
		assertEquals("#40102030", alphaColorBtn.getText());

		JPanel dimensionPanel = findControl("Size", JPanel.class);
		BorderLayout dimLayout = (BorderLayout) dimensionPanel.getLayout();
		JSpinner widthSpinner = (JSpinner) dimLayout.getLayoutComponent(BorderLayout.WEST);
		JSpinner heightSpinner = (JSpinner) dimLayout.getLayoutComponent(BorderLayout.EAST);
		configManager.setConfiguration(GROUP, "size", new Dimension(1280, 720));
		flushEdt();
		assertEquals(1280, widthSpinner.getValue());
		assertEquals(720, heightSpinner.getValue());
		assertEquals(new Dimension(1280, 720), configManager.getConfiguration(GROUP, "size", Dimension.class));

		HotkeyButton keybindBtn = findControl("Keybind", HotkeyButton.class);
		Keybind ctrlK = new Keybind(KeyEvent.VK_K, KeyEvent.CTRL_DOWN_MASK);
		configManager.setConfiguration(GROUP, "keybind", ctrlK);
		flushEdt();
		assertEquals(ctrlK, keybindBtn.getValue());
		configManager.unsetConfiguration(GROUP, "keybind");
		flushEdt();
		assertEquals(Keybind.NOT_SET, keybindBtn.getValue());

		HotkeyButton modlessBtn = findControl("Modifierless Keybind", HotkeyButton.class);
		ModifierlessKeybind keyF2 = new ModifierlessKeybind(KeyEvent.VK_F2, 0);
		configManager.setConfiguration(GROUP, "modifierlessKeybind", keyF2);
		flushEdt();
		assertEquals(keyF2, modlessBtn.getValue());

		JPanel notifPanel = findControl("Notify", JPanel.class);
		BorderLayout notifLayout = (BorderLayout) notifPanel.getLayout();
		JButton notifGear = (JButton) notifLayout.getLayoutComponent(BorderLayout.WEST);
		JCheckBox notifCheck = (JCheckBox) notifLayout.getLayoutComponent(BorderLayout.EAST);
		assertFalse(notifCheck.isSelected());
		assertFalse(notifGear.isVisible());
		configManager.setConfiguration(GROUP, "notify", Notification.ON);
		flushEdt();
		assertTrue(notifCheck.isSelected());
		assertTrue(notifGear.isVisible());
		configManager.unsetConfiguration(GROUP, "notify");
		flushEdt();
		assertFalse(notifCheck.isSelected());
		assertFalse(notifGear.isVisible());

		JList<?> list = findControl("Sound Set", JList.class);
		configManager.setConfiguration(GROUP, "soundSet", EnumSet.of(SoundOption.CUSTOM, SoundOption.MUTED));
		flushEdt();
		assertArrayEquals(new int[]{1, 2}, list.getSelectedIndices());
		configManager.setConfiguration(GROUP, "soundSet", EnumSet.noneOf(SoundOption.class));
		flushEdt();
		assertArrayEquals(new int[0], list.getSelectedIndices());
	}

	@Test
	public void testProgrammaticChangeDoesNotTriggerWarningDialog() throws Exception
	{
		JComboBox<?> warnedCombo = findControl("Warned Sound", JComboBox.class);
		assertEquals(SoundOption.DEFAULT, warnedCombo.getSelectedItem());

		configManager.setConfiguration(GROUP, "warnedSound", SoundOption.MUTED);
		flushEdt();

		assertEquals(SoundOption.MUTED, warnedCombo.getSelectedItem());
		assertEquals("Muted", warnedCombo.getToolTipText());
	}

	@Test
	public void testUnrelatedChangesDoNotRebuildOrClobberOtherControls() throws Exception
	{
		JTextArea textArea = findControl("Text", JTextArea.class);
		JCheckBox checkbox = findControl("Flag", JCheckBox.class);

		// Simulate unsaved user text in a text area
		SwingUtilities.invokeAndWait(() -> textArea.setText("unsaved draft"));

		// Change another visible key in the same group
		configManager.setConfiguration(GROUP, "flag", true);
		// Change a hidden key and an undeclared dynamic key in the same group
		configManager.setConfiguration(GROUP, "hiddenKey", "changed");
		configManager.setConfiguration(GROUP, "dynamicKey", "value");
		// Change a key in another group
		configManager.setConfiguration("othergroup", "flag", false);
		// Change an RS-profile-scoped key with the same group and key
		configManager.setConfiguration(GROUP, "rsprofile.1", "flag", false);
		flushEdt();

		assertSame(textArea, findControl("Text", JTextArea.class));
		assertSame(checkbox, findControl("Flag", JCheckBox.class));
		assertEquals("unsaved draft", textArea.getText());
		assertTrue(checkbox.isSelected());
	}

	@Test
	public void testComboBoxRevertedBeforeConfigPanelSubscriber() throws Exception
	{
		AtomicInteger events = new AtomicInteger();
		Object highPriorityPlugin = new Object()
		{
			@Subscribe(priority = 1)
			public void onConfigChanged(ConfigChanged event)
			{
				if (GROUP.equals(event.getGroup()) && "sound".equals(event.getKey()))
				{
					events.incrementAndGet();
					if (SoundOption.CUSTOM.name().equals(event.getNewValue()))
					{
						configManager.setConfiguration(GROUP, "sound", SoundOption.DEFAULT);
					}
				}
			}
		};
		eventBus.register(highPriorityPlugin);

		JComboBox<?> combo = findControl("Sound", JComboBox.class);
		SwingUtilities.invokeAndWait(() -> combo.setSelectedItem(SoundOption.CUSTOM));
		flushEdt();

		assertEquals(SoundOption.DEFAULT, combo.getSelectedItem());
		assertEquals("Default", combo.getToolTipText());
		assertEquals(2, events.get());

		eventBus.unregister(highPriorityPlugin);
	}

	@Test
	public void testConfigChangedStillUpdatesAfterProfileRebuild() throws Exception
	{
		JComboBox<?> beforeRebuild = findControl("Sound", JComboBox.class);
		eventBus.post(new ProfileChanged());
		flushEdt();

		JComboBox<?> afterRebuild = findControl("Sound", JComboBox.class);
		assertFalse(beforeRebuild == afterRebuild);

		configManager.setConfiguration(GROUP, "sound", SoundOption.MUTED);
		flushEdt();

		assertEquals(SoundOption.MUTED, afterRebuild.getSelectedItem());
		assertEquals("Muted", afterRebuild.getToolTipText());
	}

	@Test
	public void testOffEdtConfigChangeUpdatesPanel() throws Exception
	{
		JComboBox<?> combo = findControl("Sound", JComboBox.class);
		Thread worker = new Thread(() -> configManager.setConfiguration(GROUP, "sound", SoundOption.MUTED));
		worker.start();
		worker.join();
		flushEdt();

		assertEquals(SoundOption.MUTED, combo.getSelectedItem());
		assertEquals("Muted", combo.getToolTipText());
	}

	private static ConfigProfile mockProfile(long id, String name)
	{
		ConfigProfile p = mock(ConfigProfile.class);
		when(p.getId()).thenReturn(id);
		when(p.getName()).thenReturn(name);
		return p;
	}

	private void flushEdt() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
		});
	}

	private <T extends Component> T findControl(String labelName, Class<T> controlType)
	{
		Component row = findItemRow(configPanel, labelName);
		assertNotNull("Could not find config row for " + labelName, row);
		for (Component child : ((Container) row).getComponents())
		{
			if (controlType.isInstance(child))
			{
				return controlType.cast(child);
			}
		}
		throw new AssertionError("Could not find " + controlType.getSimpleName() + " in row " + labelName);
	}

	private Component findItemRow(Container container, String labelName)
	{
		for (Component child : container.getComponents())
		{
			if (child instanceof JLabel && labelName.equals(((JLabel) child).getText()))
			{
				return container;
			}
			if (child instanceof Container)
			{
				Component found = findItemRow((Container) child, labelName);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}
}
