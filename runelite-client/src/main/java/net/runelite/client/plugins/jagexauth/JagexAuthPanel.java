/*
 * Copyright (c) 2026, Adam <Adam@sigterm.info>
 * Copyright (c) 2026, LlemonDuck <napkinorton@gmail.com>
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
package net.runelite.client.plugins.jagexauth;

import com.google.common.base.MoreObjects;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.rs.auth.Account;
import net.runelite.client.rs.auth.JagexAuthService;
import net.runelite.client.rs.auth.Session;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.SwingUtil;

@Slf4j
class JagexAuthPanel extends PluginPanel
{
	private static final String CONFIG_GROUP = "jagexauth";
	private static final String DEFAULT_CHARACTER_KEY = "defaultCharacter";

	private static final ImageIcon DELETE_ICON = new ImageIcon(ImageUtil.loadImageResource(
		JagexAuthPanel.class, "/net/runelite/client/plugins/config/mdi_delete.png"));
	private static final ImageIcon JAGEX_ACCOUNT_ICON = new ImageIcon(ImageUtil.resizeImage(
		ImageUtil.loadImageResource(JagexAuthPanel.class, "icon.png"), 16, 16));
	private static final ImageIcon ON_STAR;
	private static final ImageIcon OFF_STAR;

	static
	{
		BufferedImage onStar = ImageUtil.loadImageResource(
			JagexAuthPanel.class, "/net/runelite/client/plugins/config/star_on.png");
		ON_STAR = new ImageIcon(onStar);
		OFF_STAR = new ImageIcon(ImageUtil.luminanceScale(ImageUtil.grayscaleImage(onStar), 0.77f));
	}

	private final JagexAuthService jagexAuthService;
	private final ConfigManager configManager;

	private final JPanel sessionList = new JPanel(new DynamicGridLayout(0, 1, 0, 8));
	private final JPanel actions = new JPanel(new GridLayout(0, 1, 0, 4));
	private final JButton addAccountButton = new JButton("Add Jagex Account");
	private final JLabel infoLabel = new JLabel();

	@Inject
	private JagexAuthPanel(JagexAuthService jagexAuthService, ConfigManager configManager)
	{
		this.jagexAuthService = jagexAuthService;
		this.configManager = configManager;

		setBorder(new EmptyBorder(10, 10, 10, 10));
		setLayout(new DynamicGridLayout(0, 1, 0, 10));

		sessionList.setOpaque(false);

		addAccountButton.setToolTipText("Log in to a Jagex account");
		addAccountButton.addActionListener(e -> addAccount());

		JButton legacyAccountButton = new JButton("Use Legacy Account");
		legacyAccountButton.setToolTipText("Log in with a non-Jagex account");
		legacyAccountButton.addActionListener(e -> jagexAuthService.switchJagexAccount(null, null, null));

		actions.setOpaque(false);
		actions.add(addAccountButton);
		actions.add(legacyAccountButton);
	}

	void rebuild()
	{
		List<Session> sessions = jagexAuthService.getSessions();

		removeAll();
		sessionList.removeAll();

		for (Session session : sessions)
		{
			sessionList.add(createSessionCard(session));
		}

		infoLabel.setText(sessions.isEmpty()
			? "<html>You can create a Jagex account with the Jagex Launcher.</html>"
			: "<html>Click a character to switch to it. Star a character to switch to it on startup. New characters can be created with the Jagex Launcher.</html>");

		if (!sessions.isEmpty())
		{
			add(sessionList);
		}
		add(actions);
		add(infoLabel);

		revalidate();
		repaint();
	}

	private void addAccount()
	{
		addAccountButton.setEnabled(false);
		new Thread(() ->
		{
			try
			{
				jagexAuthService.performJagexAuthFlow();
			}
			catch (Exception ex)
			{
				log.error("Unable to add Jagex account", ex);
			}
			finally
			{
				SwingUtilities.invokeLater(() ->
				{
					addAccountButton.setEnabled(true);
					rebuild();
				});
			}
		}, "JagexAuth").start();
	}

	private void removeSession(Session session)
	{
		jagexAuthService.removeSession(session);
		rebuild();
	}

	@Nullable
	Long getDefaultCharacter()
	{
		return configManager.getConfiguration(CONFIG_GROUP, DEFAULT_CHARACTER_KEY, Long.class);
	}

	private void setDefaultCharacter(@Nullable Long accountId)
	{
		if (accountId == null)
		{
			configManager.unsetConfiguration(CONFIG_GROUP, DEFAULT_CHARACTER_KEY);
		}
		else
		{
			configManager.setConfiguration(CONFIG_GROUP, DEFAULT_CHARACTER_KEY, accountId);
		}
		rebuild();
	}

	private JPanel createSessionCard(Session session)
	{
		JLabel title = new JLabel(session.getNickname(), JAGEX_ACCOUNT_ICON, SwingConstants.LEADING);
		title.setIconTextGap(6);
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(ColorScheme.BRAND_ORANGE);

		JButton removeButton = new JButton(DELETE_ICON);
		SwingUtil.removeButtonDecorations(removeButton);
		removeButton.setToolTipText("Remove account");
		removeButton.addActionListener(e -> removeSession(session));

		JPanel header = new JPanel(new BorderLayout(4, 0));
		header.setOpaque(false);
		header.setBorder(new CompoundBorder(
			new MatteBorder(0, 0, 1, 0, ColorScheme.DARK_GRAY_COLOR),
			new EmptyBorder(2, 10, 2, 0)));
		header.add(title, BorderLayout.CENTER);
		header.add(removeButton, BorderLayout.EAST);

		JPanel characters = new JPanel(new DynamicGridLayout(0, 1));
		characters.setOpaque(false);
		characters.setBorder(new EmptyBorder(2, 0, 2, 0));

		Account[] accounts = jagexAuthService.getAccounts(session.getSessionId());
		if (accounts == null || accounts.length == 0)
		{
			JLabel empty = new JLabel("No characters");
			empty.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			empty.setBorder(new EmptyBorder(6, 10, 6, 10));
			characters.add(empty);
		}
		else
		{
			for (Account account : accounts)
			{
				characters.add(createCharacterRow(session, account));
			}
		}

		JPanel card = new JPanel(new BorderLayout());
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.add(header, BorderLayout.NORTH);
		card.add(characters, BorderLayout.CENTER);
		return card;
	}

	private JPanel createCharacterRow(Session session, Account account)
	{
		JButton switchButton = new JButton(MoreObjects.firstNonNull(account.getDisplayName(), "<New Character>"));
		switchButton.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		switchButton.setBorder(new EmptyBorder(6, 10, 6, 10));
		switchButton.setHorizontalAlignment(SwingConstants.LEADING);
		switchButton.addActionListener(e -> jagexAuthService.switchJagexAccount(session, account));

		JToggleButton defaultButton = new JToggleButton(OFF_STAR);
		defaultButton.setSelectedIcon(ON_STAR);
		defaultButton.setSelected(Objects.equals(getDefaultCharacter(), account.getAccountId()));
		SwingUtil.removeButtonDecorations(defaultButton);
		SwingUtil.addModalTooltip(defaultButton, "Unset as default", "Set as default");
		defaultButton.addActionListener(e -> setDefaultCharacter(defaultButton.isSelected() ? account.getAccountId() : null));

		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		row.add(switchButton, BorderLayout.CENTER);
		row.add(defaultButton, BorderLayout.EAST);
		return row;
	}
}
