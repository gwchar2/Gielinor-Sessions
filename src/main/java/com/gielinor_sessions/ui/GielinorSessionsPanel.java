package com.gielinor_sessions.ui;

import com.gielinor_sessions.task.AssignmentTier;
import com.gielinor_sessions.task.TaskFilters;
import com.gielinor_sessions.task.TaskType;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import net.runelite.client.ui.PluginPanel;

public final class GielinorSessionsPanel extends PluginPanel
{
	private final JCheckBox diaries = new JCheckBox("Achievement diaries", true);
	private final JCheckBox skilling = new JCheckBox("Skilling", true);
	private final JCheckBox quests = new JCheckBox("Quests", false);
	private final JCheckBox bosses = new JCheckBox("Bosses", false);
	private final Map<AssignmentTier, JCheckBox> tiers = new EnumMap<>(AssignmentTier.class);
	private final JButton roll = new JButton("Roll task");
	private final JButton accept = new JButton("Accept");
	private final JButton cancel = new JButton("Cancel task");
	private final JTextArea description = wrappedText();
	private final JTextArea notice = wrappedText();
	private final JLabel tierLabel = new JLabel();
	private final JLabel progress = new JLabel();
	private final JLabel elapsed = new JLabel();
	private TaskPanelView shown = TaskPanelView.of(null, null, false, "Log in to roll a task.");

	public GielinorSessionsPanel(Consumer<TaskFilters> rollAction, LongConsumer acceptAction,
	    Runnable invalidateOffer, Consumer<TaskPanelView.CancelIntent> cancelAction)
	{
		setLayout(new BorderLayout());
		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		content.add(new JLabel("Task types"));
		content.add(diaries);
		content.add(skilling);
		content.add(quests);
		content.add(bosses);

		content.add(Box.createVerticalStrut(8));
		content.add(new JLabel("Assignment tiers"));
		JPanel tierChoices = new JPanel(new GridLayout(2, 2));
		addTier(tierChoices, AssignmentTier.EASY, "Easy", true);
		addTier(tierChoices, AssignmentTier.MEDIUM, "Medium", false);
		addTier(tierChoices, AssignmentTier.HARD, "Hard", false);
		addTier(tierChoices, AssignmentTier.ELITE, "Elite", false);
		content.add(tierChoices);

		JPanel actions = new JPanel(new GridLayout(1, 2, 4, 0));
		actions.add(roll);
		actions.add(accept);
		content.add(actions);
		content.add(cancel);
		content.add(Box.createVerticalStrut(12));

		content.add(tierLabel);
		content.add(description);
		content.add(progress);
		content.add(elapsed);
		content.add(Box.createVerticalStrut(8));
		content.add(notice);
		for (Component element : content.getComponents())
		{
			if (element instanceof JComponent)
			{
				((JComponent) element).setAlignmentX(Component.LEFT_ALIGNMENT);
			}
		}
		add(content, BorderLayout.NORTH);

		roll.addActionListener(event -> {
			setBusy();
			rollAction.accept(filters());
		});
		accept.addActionListener(event -> {
			long offerId = shown.getOfferId();
			if (offerId != 0)
			{
				setBusy();
				acceptAction.accept(offerId);
			}
		});
		cancel.addActionListener(event -> {
			TaskPanelView.CancelIntent intent = shown.getCancelIntent();
			if (intent != null)
			{
				setBusy();
				cancelAction.accept(intent);
			}
		});
		diaries.addActionListener(event -> filtersChanged(invalidateOffer));
		skilling.addActionListener(event -> filtersChanged(invalidateOffer));
		quests.addActionListener(event -> filtersChanged(invalidateOffer));
		bosses.addActionListener(event -> filtersChanged(invalidateOffer));
		tiers.values().forEach(box -> box.addActionListener(event -> filtersChanged(invalidateOffer)));
		render(shown);
	}

	public void render(TaskPanelView view)
	{
		shown = view;
		setText(description, view.getDescription());
		setText(notice, view.getNotice());
		tierLabel.setText(view.getTier());
		progress.setText(view.getProgress());
		elapsed.setText(view.getElapsed());
		elapsed.setVisible(!view.getElapsed().isEmpty());
		roll.setEnabled(view.isCanRoll());
		accept.setEnabled(view.getOfferId() != 0);
		cancel.setEnabled(view.getCancelIntent() != null);
		cancel.setVisible(view.getCancelIntent() != null);
	}

	private static void setText(JTextArea field, String value)
	{
		if (!field.getText().equals(value))
		{
			field.setText(value);
		}
		field.setVisible(!value.isEmpty());
	}

	private void filtersChanged(Runnable invalidateOffer)
	{
		accept.setEnabled(false);
		invalidateOffer.run();
	}

	private void setBusy()
	{
		roll.setEnabled(false);
		accept.setEnabled(false);
		cancel.setEnabled(false);
	}

	private TaskFilters filters()
	{
		Set<TaskType> types = EnumSet.noneOf(TaskType.class);
		if (diaries.isSelected())
		{
			types.add(TaskType.ACHIEVEMENT_DIARY);
		}
		if (skilling.isSelected())
		{
			types.add(TaskType.SKILLING);
		}
		if (quests.isSelected())
		{
			types.add(TaskType.QUEST);
		}
		if (bosses.isSelected())
		{
			types.add(TaskType.BOSS_KILL);
		}
		Set<AssignmentTier> enabledTiers = EnumSet.noneOf(AssignmentTier.class);
		tiers.forEach((tier, box) -> {
			if (box.isSelected())
			{
				enabledTiers.add(tier);
			}
		});
		return new TaskFilters(types, enabledTiers, Set.of(), Map.of());
	}

	private void addTier(JPanel group, AssignmentTier tier, String label, boolean selected)
	{
		JCheckBox box = new JCheckBox(label, selected);
		tiers.put(tier, box);
		group.add(box);
	}

	private static JTextArea wrappedText()
	{
		JTextArea text = new JTextArea();
		text.setEditable(false);
		text.setOpaque(false);
		text.setLineWrap(true);
		text.setWrapStyleWord(true);
		text.setFont(new JLabel().getFont());
		return text;
	}

	public static BufferedImage icon()
	{
		BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = icon.createGraphics();
		try
		{
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			graphics.setColor(new Color(241, 196, 116));
			graphics.drawOval(2, 2, 11, 11);
			graphics.fillPolygon(new int[]{8, 12, 8, 4}, new int[]{1, 8, 15, 8}, 4);
			graphics.setColor(new Color(67, 49, 36));
			graphics.fillOval(7, 7, 2, 2);
		}
		finally
		{
			graphics.dispose();
		}
		return icon;
	}
}
