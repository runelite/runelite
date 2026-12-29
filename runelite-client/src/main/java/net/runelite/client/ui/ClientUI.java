/*
 * Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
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
package net.runelite.client.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatNativeWindowBorder;
import com.formdev.flatlaf.util.SystemInfo;
import com.google.common.base.Strings;
import com.google.inject.Inject;
import java.awt.AWTException;
import java.awt.Canvas;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Insets;
import java.awt.LayoutManager2;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.SystemTray;
import java.awt.Taskbar;
import java.awt.Toolkit;
import java.awt.TrayIcon;
import java.awt.desktop.QuitStrategy;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.Arrays;
import java.util.function.Function;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;
import javax.swing.Box;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JFrame;
import javax.swing.JMenuBar;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.ToolTipManager;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.HyperlinkEvent;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.RuneLiteProperties;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ExpandResizeType;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.config.WarningOnExit;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseListener;
import net.runelite.client.input.MouseManager;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.ui.laf.RuneLiteRootPaneUI;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.LinkBrowser;
import net.runelite.client.util.OSType;
import net.runelite.client.util.WinUtil;

@Slf4j
@Singleton
public class ClientUI
{
	private static final String CONFIG_GROUP = "runelite";
	private static final String CONFIG_CLIENT_BOUNDS = "clientBounds";
	private static final String CONFIG_CLIENT_MAXIMIZED = "clientMaximized";
	public static final BufferedImage ICON_128 = ImageUtil.loadImageResource(ClientUI.class, "runelite_128.png");
	public static final BufferedImage ICON_16 = ImageUtil.loadImageResource(ClientUI.class, "runelite_16.png");

	private final RuneLiteConfig config;
	private final MouseManager mouseManager;
	private final Component client;
	private final ConfigManager configManager;
	private final Provider<ClientThread> clientThreadProvider;
	private final EventBus eventBus;
	private final boolean safeMode;
	private final String title;
	// defer construction until laf is set
	private final Provider<Sidebar> sidebar;

	@Getter
	private TrayIcon trayIcon;

	private final Rectangle sidebarButtonPosition = new Rectangle();
	private BufferedImage sidebarOpenIcon;
	private BufferedImage sidebarCloseIcon;

	private final Provider<ClientToolbarPanel> toolbarPanel;
	private boolean withTitleBar;

	private ContainableFrame frame;
	private JPanel content;
	private ClientPanel clientPanel;
	private Dimension lastClientSize;
	private Cursor defaultCursor;
	private RuneLiteConfig.SidebarSide sidebarSide = RuneLiteConfig.SidebarSide.RIGHT;

	private String lastNormalBounds;
	private final Timer normalBoundsTimer;
	private final Timer sidebarAspectTimer;
	private final FixedAspectResize fixedAspectResize = new FixedAspectResize();
	private final WindowResizeGesture windowResizeGesture = new WindowResizeGesture();
	private boolean constrainWindowAspect;
	@Nullable
	private Dimension pendingSidebarGameSize;

	@Inject(optional = true)
	@Named("minMemoryLimit")
	@SuppressWarnings("PMD.ImmutableField")
	private int minMemoryLimit = 400;

	@Inject(optional = true)
	@Named("recommendedMemoryLimit")
	@SuppressWarnings("PMD.ImmutableField")
	private int recommendedMemoryLimit = 512;

	@Inject
	private ClientUI(
		RuneLiteConfig config,
		MouseManager mouseManager,
		Client client,
		ConfigManager configManager,
		Provider<ClientThread> clientThreadProvider,
		EventBus eventBus,
		@Named("safeMode") boolean safeMode,
		@Named("runelite.title") String title,
		Provider<Sidebar> sidebar,
		Provider<ClientToolbarPanel> toolbarPanel
	)
	{
		this.config = config;
		this.mouseManager = mouseManager;
		this.client = (Component) client;
		this.configManager = configManager;
		this.clientThreadProvider = clientThreadProvider;
		this.eventBus = eventBus;
		this.safeMode = safeMode;
		this.title = title + (safeMode ? " (safe mode)" : "");
		this.sidebar = sidebar;
		this.toolbarPanel = toolbarPanel;

		normalBoundsTimer = new Timer(250, _ev -> setLastNormalBounds());
		normalBoundsTimer.setRepeats(false);
		sidebarAspectTimer = new Timer(160, _ev -> constrainFixedGameSize());
		sidebarAspectTimer.setRepeats(false);
	}

	@Subscribe
	private void onConfigChanged(ConfigChanged event)
	{
		if (!event.getGroup().equals(CONFIG_GROUP))
		{
			return;
		}

		var key = event.getKey();
		switch (key)
		{
			case RuneLiteConfig.SIDEBAR_SIDE:
				SwingUtilities.invokeLater(this::updateSidebar);
				break;
			case RuneLiteConfig.GAME_SIZE:
			case RuneLiteConfig.LOCK_WINDOW_SIZE:
			case RuneLiteConfig.CONTAIN_IN_SCREEN:
			case RuneLiteConfig.REMEMBER_SCREEN_BOUNDS:
			case RuneLiteConfig.WINDOW_OPACITY:
			case RuneLiteConfig.GAME_ALWAYS_ON_TOP:
			case RuneLiteConfig.USERNAME_IN_TITLE:
				SwingUtilities.invokeLater(() -> updateFrameConfig(key.equals(RuneLiteConfig.LOCK_WINDOW_SIZE)));
				break;
		}
	}

	@Subscribe
	private void onGameStateChanged(final GameStateChanged event)
	{
		if (event.getGameState() != GameState.LOGGED_IN || !config.usernameInTitle())
		{
			return;
		}

		final Client client = (Client) this.client;
		final ClientThread clientThread = clientThreadProvider.get();

		// Keep scheduling event until we get our name
		clientThread.invokeLater(() ->
		{
			if (client.getGameState() != GameState.LOGGED_IN)
			{
				return true;
			}

			final Player player = client.getLocalPlayer();

			if (player == null)
			{
				return false;
			}

			final String name = player.getName();

			if (Strings.isNullOrEmpty(name))
			{
				return false;
			}

			frame.setTitle(title + " - " + name);
			return true;
		});
	}

	/**
	 * Initialize UI.
	 */
	public void init() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			// Set some sensible swing defaults
			setupDefaults();

			RuneLiteLAF.setup();

			// Create main window
			frame = new ContainableFrame();

			if (OSType.getOSType() == OSType.MacOS)
			{
				OSXFullScreenAdapter.install(frame);
			}

			final Client client = (Client) this.client;
			String frameTitle = title;
			if (client.getLauncherDisplayName() != null && config.usernameInTitle())
			{
				frameTitle += " - " + client.getLauncherDisplayName();
			}

			frame.setTitle(frameTitle);
			frame.setIconImages(Arrays.asList(ICON_128, ICON_16));
			frame.setLocationRelativeTo(frame.getOwner());
			frame.setResizable(true);

			frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
			if (OSType.getOSType() == OSType.MacOS)
			{
				// Change the default quit strategy to CLOSE_ALL_WINDOWS so that ctrl+q
				// triggers the listener below instead of exiting.
				Desktop.getDesktop()
					.setQuitStrategy(QuitStrategy.CLOSE_ALL_WINDOWS);
			}
			frame.addWindowListener(new WindowAdapter()
			{
				@Override
				public void windowClosing(WindowEvent event)
				{
					int result = JOptionPane.OK_OPTION;

					if (showWarningOnExit())
					{
						try
						{
							result = JOptionPane.showConfirmDialog(
								frame,
								"Are you sure you want to exit?", "Exit",
								JOptionPane.OK_CANCEL_OPTION,
								JOptionPane.QUESTION_MESSAGE);
						}
						catch (Exception e)
						{
							log.warn("Unexpected exception occurred while check for confirm required", e);
						}
					}

					if (result == JOptionPane.OK_OPTION)
					{
						shutdownClient();
					}
				}
			});
			frame.addComponentListener(new ComponentAdapter()
			{
				@Override
				public void componentResized(ComponentEvent e)
				{
					windowBoundsChanged();
					if (pendingSidebarGameSize != null)
					{
						sidebarAspectTimer.restart();
					}
				}

				@Override
				public void componentMoved(ComponentEvent e)
				{
					windowBoundsChanged();
				}
			});

			content = new JPanel();
			content.setLayout(new Layout());

			clientPanel = new ClientPanel(this.client);
			content.add(clientPanel);

			content.add(sidebar.get());

			frame.setContentPane(content);
			JRootPane rootPane = frame.getRootPane();
			rootPane.putClientProperty(RuneLiteRootPaneUI.PROP_RESIZE_BEGIN, (Runnable) this::beginWindowResize);
			rootPane.putClientProperty(RuneLiteRootPaneUI.PROP_RESIZE_UPDATE, (Runnable) windowResizeGesture::resized);
			rootPane.putClientProperty(RuneLiteRootPaneUI.PROP_RESIZE_END, (Runnable) this::endWindowResize);
			frame.addWindowStateListener(_ev -> windowResizeGesture.cancel());

			// Add mouse listener
			final MouseListener mouseListener = new MouseAdapter()
			{
				@Override
				public MouseEvent mousePressed(MouseEvent mouseEvent)
				{
					if (SwingUtilities.isLeftMouseButton(mouseEvent) && sidebarButtonPosition.contains(mouseEvent.getPoint()))
					{
						SwingUtilities.invokeLater(sidebar.get()::toggleSidebar);
						mouseEvent.consume();
					}

					return mouseEvent;
				}
			};
			mouseManager.registerMouseListener(mouseListener);

			// Decorate window with custom chrome and titlebar if needed
			withTitleBar = config.enableCustomChrome();
			toolbarPanel.get().setInSidebar(!withTitleBar);

			if (withTitleBar)
			{
				JMenuBar menuBar = new JMenuBar();
				menuBar.add(Box.createGlue());
				menuBar.add(toolbarPanel.get());
				frame.setJMenuBar(menuBar);

				JRootPane rp = frame.getRootPane();
				if (FlatNativeWindowBorder.isSupported())
				{
					rp.putClientProperty(FlatClientProperties.USE_WINDOW_DECORATIONS, true);
				}
				else if (OSType.getOSType() == OSType.MacOS && SystemInfo.isMacFullWindowContentSupported)
				{
					rp.putClientProperty("apple.awt.fullWindowContent", true);
					rp.putClientProperty("apple.awt.transparentTitleBar", true);

					// use our own title if supported.
					// the native title color is determined by the application appearance,
					// which will lead to grey text on a black background if the appearance
					// is light mode.
					if (Runtime.version().feature() >= 17)
					{
						rp.putClientProperty("apple.awt.windowTitleVisible", false);
						rp.putClientProperty(RuneLiteRootPaneUI.PROP_RUNELITE_TITLEBAR, true); // enable titlebar before adjusting visibility props
						rp.putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_CLOSE, false);
						rp.putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_MAXIMIZE, false);
						rp.putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_ICONIFFY, false);
						rp.putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_ICON, false);
					}

					menuBar.setBorder(new EmptyBorder(3, 70, 3, 10));
				}
				else
				{
					if (OSType.getOSType() == OSType.Linux)
					{
						// FlatLaf explicitly checks this property when checking for custom window decorations on Linux
						JDialog.setDefaultLookAndFeelDecorated(true);
						JFrame.setDefaultLookAndFeelDecorated(true);
					}

					frame.setUndecorated(true);
					rp.setWindowDecorationStyle(JRootPane.FRAME);
				}

				frame.addWindowStateListener(_ev -> applyCustomChromeBorder());
				applyCustomChromeBorder();
			}
			else
			{
				sidebarOpenIcon = ImageUtil.loadImageResource(ClientUI.class, "open_rs.png");
				sidebarCloseIcon = ImageUtil.flipImage(sidebarOpenIcon, true, false);
			}

			// Update config
			updateFrameConfig(false);

			sidebar.get().init(withTitleBar);
			updateSidebar();
		});
	}

	private void applyCustomChromeBorder()
	{
		content.setBorder((frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH
			? null
			: new MatteBorder(4, 4, 4, 4, ColorScheme.DARKER_GRAY_COLOR));
	}

	private void updateSidebar()
	{
		sidebarSide = config.sidebarSide();
		sidebar.get().setSide(sidebarSide);
	}

	public void show()
	{
		logGraphicsEnvironment();

		SwingUtilities.invokeLater(() ->
		{
			// Layout frame
			frame.pack();

			// Create tray icon (needs to be created after frame is packed)
			if (config.enableTrayIcon())
			{
				trayIcon = createTrayIcon(ICON_16, title, frame);
			}

			// Move frame around (needs to be done after frame is packed)
			boolean appliedSize = false;
			if (config.rememberScreenBounds() && !safeMode)
			{
				appliedSize = restoreClientBoundsConfig();
				if (appliedSize)
				{
					// Adjust for insets before performing display test
					Insets insets = frame.getInsets();
					Rectangle clientBounds = frame.getBounds();

					clientBounds = new Rectangle(
						clientBounds.x + insets.left,
						clientBounds.y + insets.top,
						clientBounds.width - (insets.left + insets.right),
						clientBounds.height - (insets.top + insets.bottom)
					);

					// Check that the bounds are contained inside a valid display
					GraphicsConfiguration gc = findDisplayFromBounds(clientBounds);
					if (gc == null)
					{
						log.info("Reset client position. Client bounds: {}x{}x{}x{}",
							clientBounds.x, clientBounds.y, clientBounds.width, clientBounds.height);
						// Reset the position, but not the size
						frame.setLocationRelativeTo(frame.getOwner());
					}
				}

				if (configManager.getConfiguration(CONFIG_GROUP, CONFIG_CLIENT_MAXIMIZED) != null)
				{
					frame.setExtendedState(JFrame.MAXIMIZED_BOTH);
					// According to the documentation of JFrame#setExtendedState, if the frame isn't visible, a window
					// state change event isn't guaranteed to be fired. Since RuneLite's custom chrome borders rely on a
					// state change listener, borders need to be applied manually when maximizing prior to setVisible
					applyCustomChromeBorder();
				}
			}

			if (!appliedSize)
			{
				applyGameSize(true);
				frame.setLocationRelativeTo(frame.getOwner());
			}

			// Show frame
			frame.setVisible(true);
			// On macos setResizable needs to be called after setVisible
			frame.setResizable(!config.lockWindowSize());
			frame.toFront();
			requestFocus();
			log.debug("Showing frame {}", frame);
			frame.revalidateMinimumSize();
			// this must run after the native window border is installed on the window
			frame.updateContainsInScreen();
		});

		final int maxMemory = (int) (Runtime.getRuntime().maxMemory() / 1024L / 1024L);
		if (maxMemory < minMemoryLimit)
		{
			SwingUtilities.invokeLater(() ->
			{
				JEditorPane ep = new JEditorPane("text/html",
					"Your Java memory limit is " + maxMemory + "mb, which is lower than the recommended " + recommendedMemoryLimit + "mb.<br>" +
						"This can cause instability, and it is recommended you remove or increase this limit.<br>" +
						"Join <a href=\"" + RuneLiteProperties.getDiscordInvite() + "\">Discord</a> for assistance."
				);
				ep.addHyperlinkListener(e ->
				{
					if (e.getEventType().equals(HyperlinkEvent.EventType.ACTIVATED))
					{
						LinkBrowser.browse(e.getURL().toString());
					}
				});
				ep.setEditable(false);
				ep.setOpaque(false);
				JOptionPane.showMessageDialog(frame,
					ep, "Max memory limit low", JOptionPane.WARNING_MESSAGE);
			});
		}
	}

	private void logGraphicsEnvironment()
	{
		GraphicsEnvironment graphicsEnvironment = GraphicsEnvironment.getLocalGraphicsEnvironment();
		for (GraphicsDevice graphicsDevice : graphicsEnvironment.getScreenDevices())
		{
			GraphicsConfiguration configuration = graphicsDevice.getDefaultConfiguration();
			log.debug("Graphics device {}: bounds {} transform: {}", graphicsDevice, configuration.getBounds(), configuration.getDefaultTransform());
		}
	}

	private GraphicsConfiguration findDisplayFromBounds(final Rectangle bounds)
	{
		GraphicsDevice[] gds = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices();

		for (GraphicsDevice gd : gds)
		{
			GraphicsConfiguration gc = gd.getDefaultConfiguration();

			final Rectangle displayBounds = gc.getBounds();
			if (displayBounds.contains(bounds))
			{
				return gc;
			}
		}

		return null;
	}

	private boolean showWarningOnExit()
	{
		if (config.warningOnExit() == WarningOnExit.ALWAYS)
		{
			return true;
		}

		if (config.warningOnExit() == WarningOnExit.LOGGED_IN)
		{
			return ((Client) client).getGameState() != GameState.LOGIN_SCREEN;
		}

		return false;
	}

	private void shutdownClient()
	{
		saveClientBoundsConfig();
		ClientShutdown csev = new ClientShutdown();
		eventBus.post(csev);
		new Thread(() ->
		{
			csev.waitForAllConsumers(Duration.ofSeconds(10));

			// The client can call System.exit when it's done shutting down
			// if it doesn't though, we want to exit anyway, so race it
			((Client) client).stopNow();

			try
			{
				Thread.sleep(1000);
			}
			catch (InterruptedException ignored)
			{
			}
			System.exit(0);
		}, "RuneLite Shutdown").start();
	}

	/**
	 * Paint this component to target graphics
	 *
	 * @param graphics the graphics
	 */
	public void paint(final Graphics graphics)
	{
		assert SwingUtilities.isEventDispatchThread() : "paint must be called on EDT";
		frame.paint(graphics);
	}

	/**
	 * Gets component width.
	 *
	 * @return the width
	 */
	public int getWidth()
	{
		return frame.getWidth();
	}

	/**
	 * Gets component height.
	 *
	 * @return the height
	 */
	public int getHeight()
	{
		return frame.getHeight();
	}

	/**
	 * Returns true if this component has focus.
	 *
	 * @return true if component has focus
	 */
	public boolean isFocused()
	{
		return frame.isFocused();
	}

	/**
	 * Request focus on this component and then on client component
	 */
	public void requestFocus()
	{
		switch (OSType.getOSType())
		{
			case MacOS:
				// On macOS Component::requestFocus doesn't cause the taskbar icon to bounce, so use
				// Taskbar.requestUserAttention
				Taskbar.getTaskbar().requestUserAttention(true, true);
				break;
			default:
				frame.requestFocus();
		}

		giveClientFocus();
	}

	/**
	 * Attempt to forcibly bring the client frame to front
	 */
	public void forceFocus()
	{
		switch (OSType.getOSType())
		{
			case MacOS:
				Desktop.getDesktop().requestForeground(true);
				frame.setState(Frame.NORMAL);
				break;
			case Windows:
				WinUtil.requestForeground(frame);
				break;
			default:
				frame.requestFocus();
				break;
		}

		giveClientFocus();
	}

	/**
	 * Request user attention to the window (flash the taskbar)
	 */
	public void flashTaskbar()
	{
		if (!Taskbar.isTaskbarSupported())
		{
			log.debug("Taskbar is not supported on this platform");
			return;
		}

		Taskbar taskbar = Taskbar.getTaskbar();
		if (taskbar.isSupported(Taskbar.Feature.USER_ATTENTION_WINDOW))
		{
			taskbar.requestWindowUserAttention(frame);
		}
		else
		{
			log.debug("USER_ATTENTION_WINDOW is not supported");
		}
	}

	/**
	 * Returns current cursor set on game container
	 * @return awt cursor
	 */
	public Cursor getCurrentCursor()
	{
		return content.getCursor();
	}

	/**
	 * Returns current custom cursor or default system cursor if cursor is not set
	 * @return awt cursor
	 */
	public Cursor getDefaultCursor()
	{
		return defaultCursor != null ? defaultCursor : Cursor.getDefaultCursor();
	}

	/**
	 * Changes cursor for client window. Requires ${@link ClientUI#init()} to be called first.
	 * FIXME: This is working properly only on Windows, Linux and Mac are displaying cursor incorrectly
	 * @param image cursor image
	 * @param name  cursor name
	 */
	public void setCursor(final BufferedImage image, final String name)
	{
		if (content == null)
		{
			return;
		}

		final Point hotspot = new Point(0, 0);
		final Cursor cursorAwt = Toolkit.getDefaultToolkit().createCustomCursor(image, hotspot, name);
		defaultCursor = cursorAwt;
		setCursor(cursorAwt);
	}

	/**
	 * Changes cursor for client window. Requires ${@link ClientUI#init()} to be called first.
	 * @param cursor awt cursor
	 */
	public void setCursor(final Cursor cursor)
	{
		content.setCursor(cursor);
	}

	/**
	 * Resets client window cursor to default one.
	 * @see ClientUI#setCursor(BufferedImage, String)
	 */
	public void resetCursor()
	{
		if (content == null)
		{
			return;
		}

		defaultCursor = null;
		content.setCursor(Cursor.getDefaultCursor());
	}

	/**
	 * Get offset of game canvas in game window
	 *
	 * @return game canvas offset
	 */
	public Point getCanvasOffset()
	{
		final Canvas canvas = ((Client) client).getCanvas();
		if (canvas != null)
		{
			return SwingUtilities.convertPoint(canvas, 0, 0, frame);
		}

		return new Point(0, 0);
	}

	public Insets getInsets()
	{
		return frame.getInsets();
	}

	/**
	 * Paint UI related overlays to target graphics
	 * @param graphics target graphics
	 */
	public void paintOverlays(final Graphics2D graphics)
	{
		if (withTitleBar)
		{
			return;
		}

		final Client client = (Client) this.client;
		final int x = client.getRealDimensions().width - sidebarOpenIcon.getWidth() - 5;

		// Offset sidebar button if resizable mode logout is visible
		final Widget logoutButton = client.getWidget(InterfaceID.ToplevelPreEoc.STONE10);
		final int y = logoutButton != null && !logoutButton.isHidden() && logoutButton.getParent() != null
			? logoutButton.getHeight() + logoutButton.getRelativeY()
			: 5;

		final BufferedImage image = sidebar.get().isVisible() ? sidebarCloseIcon : sidebarOpenIcon;

		final Rectangle sidebarButtonRange = new Rectangle(x - 15, 0, image.getWidth() + 25, client.getRealDimensions().height);
		final Point mousePosition = new Point(
			client.getMouseCanvasPosition().getX() + client.getViewportXOffset(),
			client.getMouseCanvasPosition().getY() + client.getViewportYOffset());

		if (sidebarButtonRange.contains(mousePosition.getX(), mousePosition.getY()))
		{
			graphics.drawImage(image, x, y, null);
		}

		// Update button dimensions
		sidebarButtonPosition.setBounds(x, y, image.getWidth(), image.getHeight());
	}

	public GraphicsConfiguration getGraphicsConfiguration()
	{
		return frame.getGraphicsConfiguration();
	}

	private void giveClientFocus()
	{
		final Canvas c = ((Client) client).getCanvas();
		if (c != null)
		{
			c.requestFocusInWindow();
		}
		else
		{
			client.requestFocusInWindow();
		}
	}

	private void updateFrameConfig(boolean updateResizable)
	{
		if (frame == null)
		{
			return;
		}

		if (frame.getGraphicsConfiguration().getDevice().getFullScreenWindow() == null
			&& !safeMode)
		{
			frame.setOpacity(config.windowOpacity() / 100.0f);
		}

		if (config.usernameInTitle())
		{
			final Client client = (Client) this.client;
			final Player player = client.getLocalPlayer();

			String playerName = null;
			if (player != null && player.getName() != null)
			{
				playerName = player.getName();
			}
			else if (client.getLauncherDisplayName() != null)
			{
				playerName = client.getLauncherDisplayName();
			}

			if (playerName != null)
			{
				frame.setTitle(title + " - " + playerName);
			}

		}
		else
		{
			frame.setTitle(title);
		}

		if (frame.isAlwaysOnTopSupported())
		{
			frame.setAlwaysOnTop(config.gameAlwaysOnTop());
		}

		if (updateResizable)
		{
			frame.setResizable(!config.lockWindowSize());
		}

		frame.setContainedInScreen(config.containInScreen());
		frame.updateContainsInScreen();

		if (!config.rememberScreenBounds())
		{
			configManager.unsetConfiguration(CONFIG_GROUP, CONFIG_CLIENT_MAXIMIZED);
			configManager.unsetConfiguration(CONFIG_GROUP, CONFIG_CLIENT_BOUNDS);
		}

		applyGameSize(false);
	}

	private void applyGameSize(boolean force)
	{
		if (client == null)
		{
			return;
		}

		// The upper bounds are defined by the applet's max size
		// The lower bounds are defined by the client's fixed size
		int width = Math.max(Math.min(config.gameSize().width, 7680), Constants.GAME_FIXED_WIDTH);
		int height = Math.max(Math.min(config.gameSize().height, 2160), Constants.GAME_FIXED_HEIGHT);
		final Dimension size = new Dimension(width, height);

		if (force || !size.equals(lastClientSize))
		{
			lastClientSize = size;
			((Layout) content.getLayout()).forceClientSize(width, height);
		}
	}

	private void windowBoundsChanged()
	{
		// Sometimes when maximizing windowMoved can be delivered before extendedState is updated, so defer
		// actually saving for some ms to reduce the likelyhood of this
		normalBoundsTimer.stop();
		if ((frame.getExtendedState() & JFrame.MAXIMIZED_BOTH) == 0)
		{
			normalBoundsTimer.start();
		}
	}

	/**
	 * Enables proportional resizing of the fixed game area. Must be called on the EDT.
	 */
	public void setConstrainWindowAspect(boolean enabled)
	{
		assert SwingUtilities.isEventDispatchThread();
		if (constrainWindowAspect == enabled)
		{
			return;
		}

		constrainWindowAspect = enabled;
		fixedAspectResize.reset();
		windowResizeGesture.cancel();
		pendingSidebarGameSize = null;
		sidebarAspectTimer.stop();
		((RuneLiteRootPaneUI) frame.getRootPane().getUI()).setAspectResizeEnabled(enabled);
	}

	private void beginWindowResize()
	{
		if (constrainWindowAspect)
		{
			windowResizeGesture.begin();
			fixedAspectResize.useBaseline(clientPanel.getSize());
			pendingSidebarGameSize = null;
			sidebarAspectTimer.stop();
		}
	}

	private void endWindowResize()
	{
		if (windowResizeGesture.end())
		{
			frame.validate();
			constrainFixedGameSize();
		}
	}

	private void constrainFixedGameSize()
	{
		Rectangle bounds = frame.getBounds();
		if (!constrainWindowAspect || windowResizeGesture.isActive())
		{
			return;
		}
		if (!frame.isShowing() || !frame.isResizable() || frame.getExtendedState() != Frame.NORMAL
			|| frame.getGraphicsConfiguration().getDevice().getFullScreenWindow() == frame
			|| WinUtil.isWindowArranged(frame))
		{
			fixedAspectResize.reset();
			pendingSidebarGameSize = null;
			return;
		}

		Dimension gameSize = clientPanel.getSize();
		if (gameSize.width <= 0 || gameSize.height <= 0)
		{
			return;
		}

		// The aspect ratio applies to the game area after accounting for the sidebar and decorations.
		int extraWidth = bounds.width - gameSize.width;
		int extraHeight = bounds.height - gameSize.height;
		Dimension minimum = frame.getMinimumSize();
		Dimension minGameSize = new Dimension(minimum.width - extraWidth, minimum.height - extraHeight);
		Dimension maxGameSize = new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
		if (config.containInScreen() != ContainableFrame.Mode.NEVER)
		{
			Rectangle display = frame.getGraphicsConfiguration().getBounds();
			maxGameSize.setSize(display.width - extraWidth, display.height - extraHeight);
		}

		Dimension requested = gameSize;
		if (pendingSidebarGameSize != null)
		{
			requested = pendingSidebarGameSize;
			pendingSidebarGameSize = null;
			fixedAspectResize.reset();
		}
		Dimension target = fixedAspectResize.constrain(requested, minGameSize, maxGameSize);
		if (!target.equals(gameSize))
		{
			Dimension size = new Dimension(target.width + extraWidth, target.height + extraHeight);
			frame.containedSetSize(size, bounds, false);
		}
	}

	private void setLastNormalBounds()
	{
		if ((frame.getExtendedState() & JFrame.MAXIMIZED_BOTH) == 0)
		{
			Insets insets = frame.getInsets();
			char mode;
			Dimension size;
			if (config.automaticResizeType() == ExpandResizeType.KEEP_GAME_SIZE)
			{
				mode = 'g';
				size = clientPanel.getSize();
			}
			else
			{
				mode = 'c';
				size = frame.getSize();
				size.width -= insets.left + insets.right;
				size.height -= insets.top + insets.bottom;
			}
			Point point = frame.getLocation();
			point.x += insets.left;
			point.y += insets.top;
			lastNormalBounds = point.x + ":" + point.y + ":" + size.width + ":" + size.height + ":" + mode;
		}
	}

	private void saveClientBoundsConfig()
	{
		if (lastNormalBounds != null)
		{
			configManager.setConfiguration(CONFIG_GROUP, CONFIG_CLIENT_BOUNDS, lastNormalBounds);
		}

		if ((frame.getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0)
		{
			// leave the previous bounds there, so when the client starts maximized it
			// can restore to the restored size from the previous run
			configManager.setConfiguration(CONFIG_GROUP, CONFIG_CLIENT_MAXIMIZED, true);
		}
		else
		{
			configManager.unsetConfiguration(CONFIG_GROUP, CONFIG_CLIENT_MAXIMIZED);
		}
	}

	private boolean restoreClientBoundsConfig()
	{
		String str = configManager.getConfiguration(CONFIG_GROUP, CONFIG_CLIENT_BOUNDS);
		if (str == null)
		{
			return false;
		}

		try
		{
			String[] splitStr = str.split(":");
			int x = Integer.parseInt(splitStr[0]);
			int y = Integer.parseInt(splitStr[1]);
			int width = Integer.parseInt(splitStr[2]);
			int height = Integer.parseInt(splitStr[3]);
			String mode = null;
			if (splitStr.length > 4)
			{
				mode = splitStr[4];
			}

			Insets insets = frame.getInsets();

			if (mode != null)
			{
				// null mode means legacy exact frame bounds
				x -= insets.left;
				y -= insets.top;
			}

			frame.setLocation(x, y);

			if ("g".equals(mode))
			{
				((Layout) content.getLayout()).forceClientSize(width, height);
			}
			else
			{
				frame.setSize(width + insets.left + insets.right, height + insets.top + insets.bottom);
			}

			return true;
		}
		catch (RuntimeException ignored)
		{
			return false;
		}
	}

	private static void setupDefaults()
	{
		// Force heavy-weight popups/tooltips.
		// Prevents them from being obscured by the game applet.
		var tooltipManager = ToolTipManager.sharedInstance();
		tooltipManager.setLightWeightPopupEnabled(false);
		tooltipManager.setInitialDelay(300);
		tooltipManager.setDismissDelay(10_000);
		JPopupMenu.setDefaultLightWeightPopupEnabled(false);

		// Do not fill in background on repaint. Reduces flickering when
		// the applet is resized.
		System.setProperty("sun.awt.noerasebackground", "true");
	}

	@Nullable
	private static TrayIcon createTrayIcon(@Nonnull final Image icon, @Nonnull final String title, @Nonnull final Frame frame)
	{
		if (!SystemTray.isSupported())
		{
			return null;
		}

		final SystemTray systemTray = SystemTray.getSystemTray();
		final TrayIcon trayIcon = new TrayIcon(icon, title);
		trayIcon.setImageAutoSize(true);

		try
		{
			systemTray.add(trayIcon);
		}
		catch (AWTException ex)
		{
			log.debug("Unable to add system tray icon", ex);
			return trayIcon;
		}

		// Bring to front when tray icon is clicked
		trayIcon.addMouseListener(new java.awt.event.MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (OSType.getOSType() == OSType.MacOS && !frame.isFocused())
				{
					// On macOS, frame.setVisible(true) only restores focus when the visibility was previously false.
					// The frame's visibility is not set to false when the window loses focus, so we set it manually.
					// Additionally, in order to bring the window to the foreground,
					// frame.setVisible(true) calls CPlatformWindow::nativePushNSWindowToFront.
					// However, this native method is not called with activateIgnoringOtherApps:YES,
					// so any other active window will prevent our window from being brought to the front.
					// To work around this, use eawt requestForeground() via java.desktop.
					frame.setVisible(false);
					Desktop.getDesktop().requestForeground(true);
				}
				frame.setVisible(true);
				frame.setState(Frame.NORMAL); // Restore
			}
		});

		return trayIcon;
	}

	private class Layout implements LayoutManager2
	{
		private int prevState;
		private int previousContentWidth;
		private boolean doingLayout;
		private boolean previousSidebarVisible;
		private Component previousSidebarPanel;

		@Override
		public void addLayoutComponent(String name, Component comp)
		{
		}

		@Override
		public void removeLayoutComponent(Component comp)
		{
		}

		@Override
		public void addLayoutComponent(Component comp, Object constraints)
		{
		}

		@Override
		public Dimension preferredLayoutSize(Container content)
		{
			synchronized (content.getTreeLock())
			{
				return size(content, Component::getPreferredSize);
			}
		}

		@Override
		public Dimension minimumLayoutSize(Container content)
		{
			synchronized (content.getTreeLock())
			{
				return size(content, c ->
				{
					if (c == content.getComponent(1))
					{
						// the sidebar always is given it's pref width exactly
						return new Dimension(c.getPreferredSize().width, c.getMinimumSize().height);
					}

					return c.getMinimumSize();
				});
			}
		}

		void forceClientSize(int width, int height)
		{
			Component client = content.getComponent(0);
			client.setSize(width, height);
			// must adjust content height since the client height is derived from the content height
			Insets insets = content.getInsets();
			content.setSize(content.getWidth(), height + insets.top + insets.bottom);
			layout(content, true);
		}

		@Override
		public void layoutContainer(Container content)
		{
			layout(content, false);
		}

		private void layout(Container content, boolean forceSizingClient)
		{
			int changed = prevState ^ frame.getExtendedState();
			prevState = frame.getExtendedState();

			Insets insets = content.getInsets();
			int insetWidth = insets.left + insets.right;
			int insetHeight = insets.top + insets.bottom;

			Component client = content.getComponent(0);
			Sidebar sidebar = (Sidebar) content.getComponent(1);

			log.trace("starting layout  - content={} client={} sidebar={} frame={} prevContent={}", content.getWidth(), client.getWidth(), sidebar.getWidth(), frame.getWidth(), previousContentWidth);

			// adjust sidebar height first, as changing it's height can make it's min width change too
			int innerHeight = Math.max(content.getHeight() - insetHeight, Math.max(
				client.getMinimumSize().height,
				sidebar.getMinimumSize().height));
			{
				sidebar.setSize(sidebar.getWidth(), innerHeight);
			}

			Dimension minimumSize = minimumLayoutSize(content);

			int contentWidth = Math.max(minimumSize.width, content.getWidth()) - insetWidth;
			if (previousContentWidth <= 0)
			{
				previousContentWidth = contentWidth;
			}

			final int clientMinWidth = client.getMinimumSize().width;
			int clientWidth = Math.max(client.getWidth(), clientMinWidth);
			int sidebarWidth = sidebar.isVisible()
				? sidebar.getPreferredSize().width
				: 0;
			boolean sidebarVisible = sidebar.isVisible();
			Component sidebarPanel = sidebar.getOpenPanel();
			boolean sidebarChanged = sidebarVisible != previousSidebarVisible || sidebarPanel != previousSidebarPanel;
			previousSidebarVisible = sidebarVisible;
			previousSidebarPanel = sidebarPanel;

			boolean keepGameSize = (frame.getExtendedState() & Frame.MAXIMIZED_HORIZ) == 0
				&& (config.automaticResizeType() == ExpandResizeType.KEEP_GAME_SIZE || forceSizingClient);

			if (sidebarChanged && constrainWindowAspect && keepGameSize && !forceSizingClient && !windowResizeGesture.isActive())
			{
				// On opening, the window manager can briefly size the frame to the
				// new minimum. Keep the original game area through that resize.
				pendingSidebarGameSize = client.getSize();
				sidebarAspectTimer.restart();
			}

			if (keepGameSize)
			{
				// adjust client for window resizes
				clientWidth = Math.max(clientMinWidth, clientWidth + content.getWidth() - insetWidth - previousContentWidth);
			}
			else
			{
				// fit client to window
				clientWidth = Math.max(clientMinWidth, contentWidth - sidebarWidth);
			}

			// fit window to client
			int width = clientWidth + sidebarWidth;

			content.setSize(width + insetWidth, innerHeight + insetHeight);
			content.setPreferredSize(content.getSize());
			previousContentWidth = width;

			if (sidebarSide == RuneLiteConfig.SidebarSide.LEFT)
			{
				sidebar.setBounds(insets.left, insets.top, sidebarWidth, innerHeight);
				client.setBounds(insets.left + sidebarWidth, insets.top, clientWidth, innerHeight);
			}
			else
			{
				client.setBounds(insets.left, insets.top, clientWidth, innerHeight);
				sidebar.setBounds(insets.left + clientWidth, insets.top, sidebarWidth, innerHeight);
			}

			if (sidebarChanged && constrainWindowAspect && !keepGameSize)
			{
				// Keep the frame size and use the new game area as the baseline.
				pendingSidebarGameSize = null;
				fixedAspectResize.useBaseline(client.getSize());
			}

			Rectangle oldBounds = frame.getBounds();
			frame.revalidateMinimumSize();
			if ((OSType.getOSType() != OSType.Windows || (changed & Frame.MAXIMIZED_BOTH) == 0)
				&& !frame.getPreferredSize().equals(oldBounds.getSize()))
			{
				frame.containedSetSize(frame.getPreferredSize(), oldBounds, sidebarSide == RuneLiteConfig.SidebarSide.LEFT);
				if (!doingLayout)
				{
					try
					{
						// synchronously layout the frame and it's root pane so we don't get re-layouted
						// with the root pane's old size before it gets layouted automatically. This can
						// call us recursively if we calculate size wrong, so don't do that.
						doingLayout = true;
						frame.validate();
					}
					finally
					{
						doingLayout = false;
					}
				}
			}

			log.trace("finishing layout - content={} client={} sidebar={} frame={}", content.getWidth(), client.getWidth(), sidebar.getWidth(), frame.getWidth());
		}

		private Dimension size(Container content, Function<Component, Dimension> sizer)
		{
			Dimension out = new Dimension(0, 0);
			for (int i = 0; i < content.getComponentCount(); i++)
			{
				Component child = content.getComponent(i);
				if (child.isVisible())
				{
					Dimension dim = sizer.apply(child);
					out.width += dim.width;
					out.height = Math.max(out.height, dim.height);
				}
			}

			Insets is = content.getInsets();
			out.width += is.left + is.right;
			out.height += is.top + is.bottom;

			return out;
		}

		@Override
		public Dimension maximumLayoutSize(Container content)
		{
			return size(content, Component::getMaximumSize);
		}

		@Override
		public float getLayoutAlignmentX(Container target)
		{
			return 0;
		}

		@Override
		public float getLayoutAlignmentY(Container target)
		{
			return 0;
		}

		@Override
		public void invalidateLayout(Container target)
		{
		}
	}
}
