package com.movewithinventory;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.KeyCode;
import net.runelite.api.MenuAction;
import net.runelite.api.Point;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.VarClientIntChanged;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

@PluginDescriptor(
	name = "Move With Inventory",
	description = "Moves selected overlays between two saved positions, one for when the inventory is open and one for when it is closed.",
	tags = {"overlay", "layout", "position", "preset", "side", "panel"}
)
public class MoveWithInventoryPlugin extends Plugin
{
	private static final String OPEN_LAYOUT = "openLayout";
	private static final String CLOSED_LAYOUT = "closedLayout";
	/**
	 * The layout in use. Saved, since the inventory may be in a different state when the client next starts.
	 */
	private static final String CURRENT_LAYOUT = "currentLayout";

	private static final String SNAP_POSITION = "_preferredPosition";
	/**
	 * Suffixes of the config keys RuneLite saves an overlay's position in, and their default values
	 */
	private static final Map<String, String> POSITION_KEYS = Map.of(
		"_preferredLocation", "",
		SNAP_POSITION, "",
		"_origin", "AUTO",
		"_originX", "LEFT",
		"_originY", "TOP"
	);

	@Inject
	private Client client;

	@Inject
	private MoveWithInventoryConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private Gson gson;

	private MovedOverlaysPanel panel;
	private NavigationButton navigationButton;

	/**
	 * The side panel can read as closed while logging in or hopping, so wait for the first game tick
	 */
	private boolean loginSettled;

	@Provides
	MoveWithInventoryConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(MoveWithInventoryConfig.class);
	}

	@Override
	protected void startUp()
	{
		panel = new MovedOverlaysPanel(this::toggleMoved);
		navigationButton = NavigationButton.builder()
			.tooltip("Move With Inventory")
			.icon(ImageUtil.loadImageResource(getClass(), "icon.png"))
			.priority(8)
			.panel(panel)
			.build();
		updateSidebar();
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navigationButton);
		loginSettled = false;
		saveCurrentLayout();
		// Overlays moved while the plugin is off don't belong to either layout
		configManager.unsetConfiguration(MoveWithInventoryConfig.GROUP, CURRENT_LAYOUT);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (event.getGroup().equals(MoveWithInventoryConfig.GROUP))
		{
			SwingUtilities.invokeLater(this::updateSidebar);
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		// LOADING also happens during normal play
		if (event.getGameState() != GameState.LOGGED_IN && event.getGameState() != GameState.LOADING)
		{
			loginSettled = false;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		loginSettled = true;
		updateLayout();
	}

	@Subscribe
	public void onVarClientIntChanged(VarClientIntChanged event)
	{
		// Move the overlays immediately, instead of on the next game tick
		if (event.getIndex() == VarClientID.TOPLEVEL_PANEL)
		{
			updateLayout();
		}
	}

	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		if (!client.isKeyPressed(KeyCode.KC_SHIFT))
		{
			return;
		}

		final Point mouse = client.getMouseCanvasPosition();
		getOverlays().stream()
			.filter(Overlay::isMovable)
			// Plugins aren't allowed to move the inventory, equipment, spellbook or combat options
			.filter(overlay -> !overlay.getName().endsWith("_INVENTORY_PARENT"))
			.filter(overlay -> overlay.getBounds().contains(mouse.getX(), mouse.getY()))
			.min(Comparator.comparingInt(overlay -> overlay.getBounds().width * overlay.getBounds().height))
			.ifPresent(overlay -> addMenuEntry(overlay.getName()));
	}

	private void addMenuEntry(String overlay)
	{
		client.getMenu().createMenuEntry(1)
			.setOption("Move with inventory:")
			.setTarget(getMovedOverlays().contains(overlay)
				? ColorUtil.wrapWithColorTag("On", ColorScheme.PROGRESS_COMPLETE_COLOR)
				: ColorUtil.wrapWithColorTag("Off", ColorScheme.PROGRESS_ERROR_COLOR))
			.setType(MenuAction.RUNELITE_OVERLAY)
			.onClick(e -> toggleMoved(overlay));
	}

	private void toggleMoved(String overlay)
	{
		final Set<String> overlays = getMovedOverlays();
		if (!overlays.remove(overlay))
		{
			overlays.add(overlay);
		}
		config.movedOverlays(Text.toCSV(overlays));
	}

	private Set<String> getMovedOverlays()
	{
		return new HashSet<>(Text.fromCSV(config.movedOverlays()));
	}

	private List<Overlay> getOverlays()
	{
		final List<Overlay> overlays = new ArrayList<>();
		// OverlayManager can't list its overlays, so collect them with a predicate that never matches
		overlayManager.anyMatch(overlay -> !overlays.add(overlay));
		return overlays;
	}

	private void updateSidebar()
	{
		panel.update(getMovedOverlays());
		if (config.showSidebar())
		{
			clientToolbar.addNavigation(navigationButton);
		}
		else
		{
			clientToolbar.removeNavigation(navigationButton);
		}
	}

	private void updateLayout()
	{
		final boolean closed = client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL) == -1
			|| client.getVarbitValue(VarbitID.CUTSCENE_STATUS) == 1;
		final String layout = closed ? CLOSED_LAYOUT : OPEN_LAYOUT;
		if (loginSettled && !layout.equals(configManager.getConfiguration(MoveWithInventoryConfig.GROUP, CURRENT_LAYOUT)))
		{
			saveCurrentLayout();
			applyLayout(layout);
			configManager.setConfiguration(MoveWithInventoryConfig.GROUP, CURRENT_LAYOUT, layout);
		}
	}

	private void saveCurrentLayout()
	{
		final String layout = configManager.getConfiguration(MoveWithInventoryConfig.GROUP, CURRENT_LAYOUT);
		if (layout == null)
		{
			return;
		}

		// Start from the saved layout, to remember the positions of overlays that are turned off
		final Map<String, String> positions = loadLayout(layout);
		for (String overlay : getMovedOverlays())
		{
			POSITION_KEYS.keySet().forEach(suffix -> positions.put(overlay + suffix, getPosition(overlay, suffix)));
		}
		configManager.setConfiguration(MoveWithInventoryConfig.GROUP, layout, gson.toJson(positions));
	}

	private void applyLayout(String layout)
	{
		final Map<String, String> positions = loadLayout(layout);
		final Set<String> changed = new HashSet<>();
		for (String overlay : getMovedOverlays())
		{
			for (String suffix : POSITION_KEYS.keySet())
			{
				// Overlays that aren't in the layout yet stay where they are
				final String value = positions.get(overlay + suffix);
				if (value == null || value.equals(getPosition(overlay, suffix)))
				{
					continue;
				}

				changed.add(overlay);
				if (value.isEmpty())
				{
					configManager.unsetConfiguration(RuneLiteConfig.GROUP_NAME, overlay + suffix);
				}
				else
				{
					configManager.setConfiguration(RuneLiteConfig.GROUP_NAME, overlay + suffix, value);
				}
			}
		}

		if (changed.isEmpty())
		{
			return;
		}

		for (Overlay overlay : getOverlays())
		{
			// Some plugins make overlays unsnappable in their default position, which would discard the saved one
			final String snapPosition = getPosition(overlay.getName(), SNAP_POSITION);
			if (changed.contains(overlay.getName()) && !overlay.isSnappable() && !snapPosition.isEmpty())
			{
				overlay.setPosition(OverlayPosition.valueOf(snapPosition));
			}
		}

		// Makes RuneLite load the position of every overlay from its config again
		overlayManager.onProfileChanged(new ProfileChanged());
	}

	private String getPosition(String overlay, String suffix)
	{
		final String value = configManager.getConfiguration(RuneLiteConfig.GROUP_NAME, overlay + suffix);
		return value == null ? POSITION_KEYS.get(suffix) : value;
	}

	private Map<String, String> loadLayout(String layout)
	{
		final String json = configManager.getConfiguration(MoveWithInventoryConfig.GROUP, layout);
		return json == null ? new HashMap<>() : gson.fromJson(json, new TypeToken<Map<String, String>>()
		{
		}.getType());
	}
}
