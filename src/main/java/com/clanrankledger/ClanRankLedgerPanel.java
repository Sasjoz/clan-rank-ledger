package com.clanrankledger;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.DefaultListModel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

class ClanRankLedgerPanel extends PluginPanel
{
	private static final Color RANK_UP_COLOR = new Color(0x3CFF3C);
	private static final Color TOO_HIGH_COLOR = new Color(0xFF0000);

	private static final String SHOW_RANK_UPS = "Needs a rank up";
	private static final String SHOW_TOO_HIGH = "Ranked higher than expected";
	private static final String SHOW_ATTENTION = "Needs any change";
	private static final String SHOW_ALL = "All members";
	private static final Color MUTED_COLOR = ColorScheme.LIGHT_GRAY_COLOR.darker();
	private static final Color WARN_COLOR = new Color(0xFFB347);

	private final ClanRankLedgerPlugin plugin;

	private final JLabel titleLabel = new JLabel("Clan Rank Ledger");
	private final JLabel summaryLabel = new JLabel(" ");
	private final JLabel tooHighLabel = new JLabel(" ");
	private final JTextField searchField = new JTextField();
	private final JComboBox<String> showFilter = new JComboBox<>(new String[]{SHOW_RANK_UPS, SHOW_TOO_HIGH, SHOW_ATTENTION, SHOW_ALL});
	private final JCheckBox showIgnored = new JCheckBox("Show ignored members", false);
	private final DefaultListModel<MemberStatus> model = new DefaultListModel<>();
	private final JList<MemberStatus> list = new JList<>(model);

	private List<MemberStatus> all = Collections.emptyList();

	ClanRankLedgerPanel(ClanRankLedgerPlugin plugin)
	{
		super(false);
		this.plugin = plugin;

		setLayout(new BorderLayout(0, 6));
		setBorder(new EmptyBorder(8, 8, 8, 8));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		add(buildHeader(), BorderLayout.NORTH);
		add(buildList(), BorderLayout.CENTER);
		add(buildFooter(), BorderLayout.SOUTH);
	}

	private JPanel buildHeader()
	{
		JPanel header = new JPanel();
		header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
		header.setOpaque(false);

		titleLabel.setFont(FontManager.getRunescapeBoldFont());
		titleLabel.setForeground(Color.WHITE);
		summaryLabel.setFont(FontManager.getRunescapeSmallFont());
		summaryLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		tooHighLabel.setFont(FontManager.getRunescapeSmallFont());
		tooHighLabel.setForeground(TOO_HIGH_COLOR);
		tooHighLabel.setVisible(false);

		JButton refresh = new JButton("Refresh");
		refresh.setToolTipText("Reload members from the game");
		refresh.addActionListener(e -> plugin.refresh());

		JPanel top = new JPanel(new BorderLayout());
		top.setOpaque(false);
		top.add(titleLabel, BorderLayout.CENTER);
		top.add(refresh, BorderLayout.EAST);

		searchField.setToolTipText("Search by name or rank");
		searchField.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				applyFilter();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				applyFilter();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				applyFilter();
			}
		});

		showFilter.setSelectedItem(SHOW_ATTENTION);
		showFilter.setFont(FontManager.getRunescapeSmallFont());
		showFilter.addActionListener(e -> applyFilter());

		for (JCheckBox cb : new JCheckBox[]{showIgnored})
		{
			cb.setOpaque(false);
			cb.setFont(FontManager.getRunescapeSmallFont());
			cb.addActionListener(e -> applyFilter());
		}

		JLabel searchLabel = new JLabel("Search");
		searchLabel.setFont(FontManager.getRunescapeSmallFont());
		JLabel showLabel = new JLabel("Show");
		showLabel.setFont(FontManager.getRunescapeSmallFont());

		for (JComponent c : new JComponent[]{top, summaryLabel, tooHighLabel, searchLabel, searchField, showLabel, showFilter, showIgnored})
		{
			c.setAlignmentX(Component.LEFT_ALIGNMENT);
			c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
			header.add(c);
			header.add(Box.createVerticalStrut(4));
		}
		return header;
	}

	private JScrollPane buildList()
	{
		list.setCellRenderer(new MemberRenderer());
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setBackground(ColorScheme.DARK_GRAY_COLOR);
		list.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				maybeShowMenu(e);
			}

			@Override
			public void mouseReleased(MouseEvent e)
			{
				maybeShowMenu(e);
			}
		});

		JScrollPane scroll = new JScrollPane(list);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		return scroll;
	}

	private JPanel buildFooter()
	{
		JPanel footer = new JPanel(new GridLayout(0, 1, 0, 4));
		footer.setOpaque(false);

		JButton copyList = new JButton("Copy rank-up list");
		copyList.setToolTipText("Copy everyone who needs a rank up as text, e.g. to post in Discord");
		copyList.addActionListener(e -> copyRankUpList());

		JPanel share = new JPanel(new GridLayout(1, 2, 4, 0));
		share.setOpaque(false);
		JButton export = new JButton("Share settings");
		export.setToolTipText("Copy a code with your rules, ignored ranks/members and custom join dates");
		export.addActionListener(e -> exportSettings());
		JButton importBtn = new JButton("Import");
		importBtn.setToolTipText("Import a share code from your clipboard");
		importBtn.addActionListener(e -> importSettings());
		share.add(export);
		share.add(importBtn);

		JLabel hint = new JLabel("<html>Right-click a member to ignore them or set a custom join date.</html>");
		hint.setFont(FontManager.getRunescapeSmallFont());
		hint.setForeground(MUTED_COLOR);

		footer.add(copyList);
		footer.add(share);
		footer.add(hint);
		return footer;
	}

	// ---------------------------------------------------------------- data

	void update(String clanName, List<MemberStatus> statuses, String message)
	{
		titleLabel.setText(clanName != null ? clanName : "Clan Rank Ledger");
		all = new ArrayList<>(statuses);
		all.sort(Comparator
			.comparing((MemberStatus s) -> s.needsRankUp() ? 0 : s.isRankTooHigh() ? 1 : 2)
			.thenComparing(s -> s.getName().toLowerCase(Locale.ROOT)));

		if (message != null)
		{
			summaryLabel.setText(message);
			summaryLabel.setToolTipText(message);
			tooHighLabel.setVisible(false);
		}
		else
		{
			long rankUps = all.stream().filter(MemberStatus::needsRankUp).count();
			long tooHigh = all.stream().filter(MemberStatus::isRankTooHigh).count();
			summaryLabel.setText(all.size() + " members, " + rankUps + " need a rank up");
			summaryLabel.setToolTipText(null);
			tooHighLabel.setText(tooHigh + " ranked higher than expected");
			tooHighLabel.setVisible(tooHigh > 0);
		}
		revalidate();
		applyFilter();
	}

	private void applyFilter()
	{
		String q = searchField.getText().trim().toLowerCase(Locale.ROOT);
		MemberStatus selected = list.getSelectedValue();
		model.clear();
		for (MemberStatus s : all)
		{
			Object show = showFilter.getSelectedItem();
			if ((SHOW_RANK_UPS.equals(show) && !s.needsRankUp())
				|| (SHOW_TOO_HIGH.equals(show) && !s.isRankTooHigh())
				|| (SHOW_ATTENTION.equals(show) && !s.needsAttention()))
			{
				continue;
			}
			if (!showIgnored.isSelected() && s.isIgnored())
			{
				continue;
			}
			if (!q.isEmpty()
				&& !s.getName().toLowerCase(Locale.ROOT).contains(q)
				&& !s.getCurrentTitle().toLowerCase(Locale.ROOT).contains(q))
			{
				continue;
			}
			model.addElement(s);
		}
		if (selected != null)
		{
			list.setSelectedValue(selected, false);
		}
	}

	// ---------------------------------------------------------------- actions

	private void maybeShowMenu(MouseEvent e)
	{
		if (!e.isPopupTrigger())
		{
			return;
		}
		int idx = list.locationToIndex(e.getPoint());
		if (idx < 0 || !list.getCellBounds(idx, idx).contains(e.getPoint()))
		{
			return;
		}
		list.setSelectedIndex(idx);
		MemberStatus s = model.get(idx);

		JPopupMenu menu = new JPopupMenu();

		boolean memberIgnored = s.getState() == MemberStatus.State.IGNORED_MEMBER;
		JMenuItem ignore = new JMenuItem(memberIgnored ? "Stop ignoring " + s.getName() : "Ignore " + s.getName());
		ignore.addActionListener(a -> plugin.setIgnored(s.getName(), !memberIgnored));
		menu.add(ignore);

		boolean rankIgnored = s.getState() == MemberStatus.State.IGNORED_RANK;
		JMenuItem ignoreRank = new JMenuItem(rankIgnored
			? "Stop ignoring rank " + s.getCurrentTitle()
			: "Ignore everyone ranked " + s.getCurrentTitle());
		ignoreRank.addActionListener(a -> plugin.setIgnoredRank(s.getCurrentTitle(), !rankIgnored));
		menu.add(ignoreRank);

		menu.addSeparator();

		JMenuItem setDate = new JMenuItem("Set custom join date...");
		setDate.addActionListener(a -> promptJoinDate(s));
		menu.add(setDate);

		if (s.isCustomJoinDate())
		{
			JMenuItem clearDate = new JMenuItem("Use in-game join date");
			clearDate.addActionListener(a -> plugin.setCustomJoinDate(s.getName(), null));
			menu.add(clearDate);
		}

		menu.addSeparator();
		JMenuItem copyName = new JMenuItem("Copy name");
		copyName.addActionListener(a -> copyToClipboard(s.getName()));
		menu.add(copyName);

		menu.show(list, e.getX(), e.getY());
	}

	private void promptJoinDate(MemberStatus s)
	{
		String current = ConfigText.formatDate(s.getJoinDate() != null ? s.getJoinDate() : LocalDate.now());
		Object input = JOptionPane.showInputDialog(this,
			"Join date for " + s.getName() + " (" + ConfigText.DATE_PATTERN + "):",
			"Custom join date",
			JOptionPane.PLAIN_MESSAGE, null, null, current);
		if (input == null)
		{
			return;
		}
		try
		{
			LocalDate date = ConfigText.parseDate(input.toString());
			if (date.isAfter(LocalDate.now()))
			{
				JOptionPane.showMessageDialog(this, "The join date can't be in the future.", "Custom join date", JOptionPane.WARNING_MESSAGE);
				return;
			}
			plugin.setCustomJoinDate(s.getName(), date);
		}
		catch (DateTimeException ex)
		{
			JOptionPane.showMessageDialog(this, "Use the format " + ConfigText.DATE_PATTERN + ", e.g. 14-03-2025.", "Custom join date", JOptionPane.WARNING_MESSAGE);
		}
	}

	private void copyRankUpList()
	{
		StringBuilder sb = new StringBuilder();
		appendSection(sb, "Rank up:", MemberStatus::needsRankUp);
		appendSection(sb, "Ranked higher than expected:", MemberStatus::isRankTooHigh);
		if (sb.length() == 0)
		{
			JOptionPane.showMessageDialog(this, "Nobody needs a rank change right now.", "Clan Rank Ledger", JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		copyToClipboard(sb.toString().trim());
		JOptionPane.showMessageDialog(this, "Rank-up list copied to clipboard.", "Clan Rank Ledger", JOptionPane.INFORMATION_MESSAGE);
	}

	private void appendSection(StringBuilder sb, String heading, java.util.function.Predicate<MemberStatus> filter)
	{
		boolean first = true;
		for (MemberStatus s : all)
		{
			if (!filter.test(s))
			{
				continue;
			}
			if (first)
			{
				if (sb.length() > 0)
				{
					sb.append('\n');
				}
				sb.append(heading).append('\n');
				first = false;
			}
			sb.append(s.getName()).append(": ").append(s.getCurrentTitle())
				.append(" -> ").append(s.getTargetTitle() != null ? s.getTargetTitle() : "no rank yet")
				.append(" (").append(s.getDays()).append(" days)\n");
		}
	}

	private void exportSettings()
	{
		copyToClipboard(plugin.createShareCode());
		JOptionPane.showMessageDialog(this,
			"<html>Share code copied to clipboard.<br>"
				+ "Send it to your staff; they can paste it with <b>Import</b>.</html>",
			"Share settings", JOptionPane.INFORMATION_MESSAGE);
	}

	private void importSettings()
	{
		String text;
		try
		{
			text = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
		}
		catch (Exception ex)
		{
			JOptionPane.showMessageDialog(this, "Copy a share code to your clipboard first.", "Import", JOptionPane.WARNING_MESSAGE);
			return;
		}

		SharedSettings s;
		try
		{
			s = plugin.readShareCode(text);
		}
		catch (IllegalArgumentException ex)
		{
			JOptionPane.showMessageDialog(this, ex.getMessage() + ".", "Import", JOptionPane.WARNING_MESSAGE);
			return;
		}

		String summary = "<html>Import settings" + (s.getClan() != null ? " for <b>" + escape(s.getClan()) + "</b>" : "") + "?<br><br>"
			+ ConfigText.parseRules(s.getRankRules()).size() + " rank rules<br>"
			+ s.getIgnoredRanks().size() + " ignored ranks<br>"
			+ s.getIgnoredMembers().size() + " ignored members<br>"
			+ s.getJoinDates().size() + " custom join dates<br><br>"
			+ "<b>Merge</b> keeps your own ignores and dates and adds these.<br>"
			+ "<b>Replace</b> overwrites all of your settings above.</html>";
		Object[] options = {"Merge", "Replace", "Cancel"};
		int choice = JOptionPane.showOptionDialog(this, summary, "Import settings",
			JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
		if (choice == 0 || choice == 1)
		{
			plugin.applyShareCode(s, choice == 1);
		}
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private static void copyToClipboard(String text)
	{
		StringSelection sel = new StringSelection(text);
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, null);
	}

	// ---------------------------------------------------------------- rendering

	private static final class MemberRenderer extends JPanel implements ListCellRenderer<MemberStatus>
	{
		private final JLabel name = new JLabel();
		private final JLabel rank = new JLabel();
		private final JLabel joined = new JLabel();

		MemberRenderer()
		{
			setLayout(new GridLayout(3, 1));
			setBorder(new EmptyBorder(4, 6, 4, 6));
			name.setFont(FontManager.getRunescapeBoldFont());
			rank.setFont(FontManager.getRunescapeSmallFont());
			joined.setFont(FontManager.getRunescapeSmallFont());
			joined.setForeground(MUTED_COLOR);
			add(name);
			add(rank);
			add(joined);
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends MemberStatus> list, MemberStatus s, int index,
			boolean isSelected, boolean cellHasFocus)
		{
			setBackground(isSelected ? ColorScheme.DARKER_GRAY_HOVER_COLOR
				: (index % 2 == 0 ? ColorScheme.DARKER_GRAY_COLOR : ColorScheme.DARK_GRAY_COLOR));

			name.setText(s.getName());
			name.setForeground(s.needsRankUp() ? RANK_UP_COLOR : s.isRankTooHigh() ? TOO_HIGH_COLOR : s.isIgnored() ? MUTED_COLOR : Color.WHITE);

			rank.setText(rankLine(s));
			rank.setForeground(s.getState() == MemberStatus.State.UNKNOWN_TARGET || s.getState() == MemberStatus.State.NO_JOIN_DATE
				? WARN_COLOR : ColorScheme.LIGHT_GRAY_COLOR);

			if (s.getJoinDate() != null)
			{
				joined.setText("Joined " + ConfigText.formatDate(s.getJoinDate()) + (s.isCustomJoinDate() ? " (custom)" : "")
					+ " • " + s.getDays() + " days");
			}
			else
			{
				joined.setText("Join date unknown");
			}
			return this;
		}

		private static String rankLine(MemberStatus s)
		{
			switch (s.getState())
			{
				case RANK_UP:
					return s.getCurrentTitle() + " → " + s.getTargetTitle();
				case TOO_HIGH:
					return s.getCurrentTitle() + " • expected " + (s.getTargetTitle() != null ? s.getTargetTitle() : "no rank yet");
				case IGNORED_MEMBER:
					return s.getCurrentTitle() + " • ignored member";
				case IGNORED_RANK:
					return s.getCurrentTitle() + " • ignored rank";
				case NO_JOIN_DATE:
					return s.getCurrentTitle() + " • set a custom join date";
				case UNKNOWN_TARGET:
					return s.getCurrentTitle() + " • clan has no \"" + s.getTargetTitle() + "\" rank";
				case TOO_NEW:
				case OK:
				default:
					if (s.getNextTitle() != null)
					{
						return s.getCurrentTitle() + " • " + s.getNextTitle() + " in " + s.getDaysUntilNext() + "d";
					}
					return s.getCurrentTitle();
			}
		}
	}
}
