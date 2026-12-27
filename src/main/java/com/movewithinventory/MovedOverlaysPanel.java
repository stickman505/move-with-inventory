package com.movewithinventory;

import java.awt.BorderLayout;
import java.awt.Color;
import java.util.Comparator;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import lombok.RequiredArgsConstructor;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.PluginErrorPanel;
import org.apache.commons.text.WordUtils;

@RequiredArgsConstructor
class MovedOverlaysPanel extends PluginPanel
{
	private final Consumer<String> onRemove;

	void update(Set<String> overlays)
	{
		removeAll();
		if (overlays.isEmpty())
		{
			final PluginErrorPanel emptyPanel = new PluginErrorPanel();
			emptyPanel.setContent("No overlays tagged to move yet",
				"Hold Shift, right-click an overlay<br>in game and choose<br>Move with inventory.");
			add(emptyPanel);
		}
		else
		{
			final JLabel title = new JLabel("Moves with inventory");
			title.setFont(FontManager.getRunescapeBoldFont());
			title.setForeground(Color.WHITE);
			add(title);
			overlays.stream()
				.sorted(Comparator.comparing(MovedOverlaysPanel::getDisplayName))
				.forEach(this::addRow);
		}
		revalidate();
		repaint();
	}

	private void addRow(String overlay)
	{
		final JLabel name = new JLabel(getDisplayName(overlay));
		name.setToolTipText(overlay);
		name.setForeground(ColorScheme.PROGRESS_COMPLETE_COLOR);

		final JButton remove = new JButton("\u00d7");
		remove.setToolTipText("Stop moving with inventory");
		remove.setForeground(ColorScheme.PROGRESS_ERROR_COLOR);
		remove.setContentAreaFilled(false);
		remove.setBorder(new EmptyBorder(0, 10, 0, 10));
		remove.addActionListener(e -> onRemove.accept(overlay));

		final JPanel row = new JPanel(new BorderLayout());
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(new EmptyBorder(7, 8, 7, 0));
		row.add(name, BorderLayout.CENTER);
		row.add(remove, BorderLayout.EAST);
		add(row);
	}

	/**
	 * Makes an overlay's internal name readable. For example, RESIZABLE_MINIMAP_WIDGET
	 * becomes Minimap, and XpGlobesOverlay becomes Xp Globes.
	 */
	static String getDisplayName(String overlay)
	{
		final String name = overlay
			.replaceAll("RESIZABLE_|VIEWPORT_|BOTTOM_LINE_|_STONES|_WIDGET|_PARENT|_CONTAINER|_?(?i:overlay)$|_?\\d{9,}$", "")
			.replaceAll("(?<=[a-z])(?=[A-Z])", " ")
			.replace('_', ' ');
		return name.isEmpty() ? overlay : WordUtils.capitalizeFully(name);
	}
}
