package com.clanrankledger;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;

/**
 * Highlights members needing a rank up in the in-game clan Member list and can
 * optionally hide every other row. Must only be used on the client thread.
 *
 * <p>The game redraws the list (sort, search, rank filter) with scripts that may reset
 * widgets we changed. Every change is remembered together with the value we applied, so
 * when the current value no longer matches what we applied we know the game redrew it
 * and take the new value as the original.</p>
 */
@Singleton
class MemberListDecorator
{
	private static final String TARGET_SEPARATOR = " -> ";
	private static final int[] COLUMNS = {
		InterfaceID.ClansMembers.NAME,
		InterfaceID.ClansMembers.COLUMN1,
		InterfaceID.ClansMembers.COLUMN2,
	};
	private static final int[] SCROLL_CANDIDATES = {
		InterfaceID.ClansMembers.SCROLLCONTENTS,
		InterfaceID.ClansMembers.NAME,
		InterfaceID.ClansMembers.COLUMN1,
		InterfaceID.ClansMembers.COLUMN2,
	};

	private final Client client;
	private final ClanRankLedgerConfig config;

	private final Map<Widget, TextState> texts = new IdentityHashMap<>();
	private final Map<Widget, LayoutState> layouts = new IdentityHashMap<>();
	private final Map<Widget, ScrollState> scrolls = new IdentityHashMap<>();

	private static final String SET_RANK_PREFIX = "set rank for ";
	private static final int BUTTON_WIDTH = 104;
	private static final int BUTTON_HEIGHT = 20;
	private static final int BUTTON_RIGHT = 32;
	private static final int BUTTON_TOP = 5;
	private static final int BUTTON_TEXT_COLOR = 0xFF981F;
	private static final int BUTTON_HOVER_COLOR = 0xFFFFFF;

	/** Called on the client thread when the in-game "rank-ups only" button is clicked. */
	private Runnable toggleHandler = () ->
	{
	};
	private Widget buttonParent;
	private Widget buttonBackground;
	private Widget buttonBorder;
	private Widget buttonText;
	private boolean buttonHovered;

	private static final class TextState
	{
		int color;
		String text;
		int appliedColor;
		String appliedText;
	}

	private static final class LayoutState
	{
		int y;
		boolean hidden;
		int appliedY;
		boolean appliedHidden;
	}

	private static final class ScrollState
	{
		int height;
		int appliedHeight;
	}

	@Inject
	MemberListDecorator(Client client, ClanRankLedgerConfig config)
	{
		this.client = client;
		this.config = config;
	}

	void update(Map<String, MemberStatus> statuses)
	{
		Widget nameColumn = client.getWidget(InterfaceID.ClansMembers.NAME);
		if (nameColumn == null || nameColumn.isHidden())
		{
			// Interface closed: its widgets are gone.
			texts.clear();
			layouts.clear();
			scrolls.clear();
			forgetButton();
			return;
		}

		forgetRedrawnWidgets();
		MemberListFilter mode = config.memberListFilter();
		updateToggleButton(mode);

		boolean highlight = config.highlightMemberList() && !statuses.isEmpty();
		boolean filter = mode != MemberListFilter.ALL && !statuses.isEmpty();

		if (highlight)
		{
			applyHighlight(nameColumn, statuses);
		}
		else
		{
			restoreTexts();
		}

		if (filter)
		{
			applyFilter(nameColumn, statuses, mode);
		}
		else
		{
			restoreLayout();
		}
	}

	void restore()
	{
		if (client.getWidget(InterfaceID.ClansMembers.NAME) == null)
		{
			texts.clear();
			layouts.clear();
			scrolls.clear();
			forgetButton();
			return;
		}
		forgetRedrawnWidgets();
		restoreTexts();
		restoreLayout();
		for (Widget w : new Widget[]{buttonBackground, buttonBorder, buttonText})
		{
			if (w != null)
			{
				w.setHidden(true);
			}
		}
		forgetButton();
	}

	void setToggleHandler(Runnable handler)
	{
		toggleHandler = handler;
	}

	// ---------------------------------------------------------------- highlight

	private void applyHighlight(Widget nameColumn, Map<String, MemberStatus> statuses)
	{
		Set<Widget> wanted = Collections.newSetFromMap(new IdentityHashMap<>());
		Map<Integer, MemberStatus> rankUpRows = new HashMap<>();

		for (Widget w : textChildren(nameColumn))
		{
			MemberStatus s = statuses.get(ConfigText.normalize(originalText(w)));
			if (s != null && s.needsAttention())
			{
				setText(w, colorFor(s), originalText(w));
				wanted.add(w);
				rankUpRows.put(originalY(w), s);
			}
		}

		Widget rankColumn = client.getWidget(InterfaceID.ClansMembers.COLUMN1);
		if (rankColumn != null && !rankUpRows.isEmpty())
		{
			for (Widget w : textChildren(rankColumn))
			{
				MemberStatus s = rankUpRows.get(originalY(w));
				String base = originalText(w);
				// The column has a dropdown; only touch it while it shows the rank.
				if (s == null || !ConfigText.normalize(base).equals(ConfigText.normalize(s.getCurrentTitle())))
				{
					continue;
				}
				setText(w, colorFor(s), config.showTargetRank() && s.getTargetTitle() != null
					? base + TARGET_SEPARATOR + s.getTargetTitle()
					: base);
				wanted.add(w);
			}
		}

		highlightRankDropdown(statuses, wanted);

		texts.entrySet().removeIf(e ->
		{
			if (wanted.contains(e.getKey()))
			{
				return false;
			}
			e.getKey().setTextColor(e.getValue().color).setText(e.getValue().text);
			return true;
		});
	}

	private void setText(Widget w, int color, String text)
	{
		TextState st = texts.get(w);
		if (st == null)
		{
			st = new TextState();
			st.color = w.getTextColor();
			st.text = w.getText();
			texts.put(w, st);
		}
		if (st.appliedColor != color || !text.equals(st.appliedText) || w.getTextColor() != color || !text.equals(w.getText()))
		{
			w.setTextColor(color);
			w.setText(text);
		}
		st.appliedColor = color;
		st.appliedText = text;
	}

	private String originalText(Widget w)
	{
		TextState st = texts.get(w);
		String t = st != null ? st.text : w.getText();
		return t != null ? t : "";
	}

	private void restoreTexts()
	{
		texts.forEach((w, st) -> w.setTextColor(st.color).setText(st.text));
		texts.clear();
	}

	/**
	 * When the "Set rank for NAME:" dropdown is open for a member who needs a rank up,
	 * highlight the rank they should get.
	 */
	private void highlightRankDropdown(Map<String, MemberStatus> statuses, Set<Widget> wanted)
	{
		// The dropdown can live in a nested or separate interface, so look at everything
		// visible except the (large) member list columns.
		List<Widget> candidates = new ArrayList<>();
		Widget[] roots = client.getWidgetRoots();
		if (roots != null)
		{
			for (Widget root : roots)
			{
				collectTexts(root, candidates, 0);
			}
		}

		MemberStatus member = null;
		int dropdownGroup = -1;
		for (Widget w : candidates)
		{
			String text = ConfigText.normalize(originalText(w));
			if (text.startsWith(SET_RANK_PREFIX))
			{
				String name = text.substring(SET_RANK_PREFIX.length());
				if (name.endsWith(":"))
				{
					name = name.substring(0, name.length() - 1);
				}
				member = statuses.get(ConfigText.normalize(name));
				dropdownGroup = w.getId() >>> 16;
				break;
			}
		}
		if (member == null || !member.needsAttention() || member.getTargetTitle() == null)
		{
			return;
		}
		int color = colorFor(member);

		String target = ConfigText.normalize(member.getTargetTitle());
		for (Widget w : candidates)
		{
			if (w != buttonText && (w.getId() >>> 16) == dropdownGroup
				&& ConfigText.normalize(originalText(w)).equals(target))
			{
				setText(w, color, originalText(w));
				wanted.add(w);
			}
		}
	}

	private int colorFor(MemberStatus s)
	{
		Color c = s.isRankTooHigh() ? config.tooHighColor() : config.highlightColor();
		return c.getRGB() & 0xFFFFFF;
	}

	private static void collectTexts(Widget w, List<Widget> out, int depth)
	{
		if (w == null || w.isSelfHidden() || depth > 40)
		{
			return;
		}
		int id = w.getId();
		if (id == InterfaceID.ClansMembers.NAME || id == InterfaceID.ClansMembers.COLUMN1 || id == InterfaceID.ClansMembers.COLUMN2)
		{
			return;
		}
		if (w.getType() == WidgetType.TEXT)
		{
			out.add(w);
		}
		for (Widget[] children : new Widget[][]{w.getDynamicChildren(), w.getStaticChildren(), w.getNestedChildren()})
		{
			if (children != null)
			{
				for (Widget c : children)
				{
					collectTexts(c, out, depth + 1);
				}
			}
		}
	}

	// ---------------------------------------------------------------- toggle button

	private void updateToggleButton(MemberListFilter mode)
	{
		if (buttonText == null || !isChildOf(buttonParent, buttonText))
		{
			createToggleButton();
		}
		if (buttonText == null)
		{
			return;
		}
		String text = mode.getButtonText();
		int color;
		if (buttonHovered)
		{
			color = BUTTON_HOVER_COLOR;
		}
		else if (mode == MemberListFilter.RANK_UPS)
		{
			color = config.highlightColor().getRGB() & 0xFFFFFF;
		}
		else if (mode == MemberListFilter.TOO_HIGH)
		{
			color = config.tooHighColor().getRGB() & 0xFFFFFF;
		}
		else
		{
			color = BUTTON_TEXT_COLOR;
		}
		if (!text.equals(buttonText.getText()) || buttonText.getTextColor() != color)
		{
			buttonText.setText(text);
			buttonText.setTextColor(color);
		}
	}

	private void createToggleButton()
	{
		forgetButton();
		Widget parent = null;
		for (int id : new int[]{InterfaceID.ClansMembers.UNIVERSE, InterfaceID.ClansMembers.FRAME, InterfaceID.ClansMembers.INFINITE})
		{
			Widget w = client.getWidget(id);
			if (w != null && w.getType() == WidgetType.LAYER)
			{
				parent = w;
				break;
			}
		}
		if (parent == null)
		{
			return;
		}

		buttonBackground = parent.createChild(-1, WidgetType.RECTANGLE);
		buttonBackground.setFilled(true);
		buttonBackground.setTextColor(0x3A352D);
		layoutButtonPart(buttonBackground);

		buttonBorder = parent.createChild(-1, WidgetType.RECTANGLE);
		buttonBorder.setFilled(false);
		buttonBorder.setTextColor(0x0E0E0C);
		layoutButtonPart(buttonBorder);

		buttonText = parent.createChild(-1, WidgetType.TEXT);
		buttonText.setFontId(FontID.PLAIN_11);
		buttonText.setTextShadowed(true);
		buttonText.setXTextAlignment(WidgetTextAlignment.CENTER);
		buttonText.setYTextAlignment(WidgetTextAlignment.CENTER);
		buttonText.setTextColor(BUTTON_TEXT_COLOR);
		buttonText.setText(MemberListFilter.ALL.getButtonText());
		buttonText.setName("Member list");
		buttonText.setAction(0, "Change filter");
		buttonText.setHasListener(true);
		buttonText.setNoClickThrough(true);
		buttonText.setOnOpListener((JavaScriptCallback) ev -> toggleHandler.run());
		buttonText.setOnMouseOverListener((JavaScriptCallback) ev -> setHovered(true));
		buttonText.setOnMouseLeaveListener((JavaScriptCallback) ev -> setHovered(false));
		layoutButtonPart(buttonText);

		buttonParent = parent;
	}

	private void setHovered(boolean hovered)
	{
		buttonHovered = hovered;
		updateToggleButton(config.memberListFilter());
	}

	private static void layoutButtonPart(Widget w)
	{
		w.setXPositionMode(WidgetPositionMode.ABSOLUTE_RIGHT);
		w.setYPositionMode(WidgetPositionMode.ABSOLUTE_TOP);
		w.setOriginalX(BUTTON_RIGHT);
		w.setOriginalY(BUTTON_TOP);
		w.setOriginalWidth(BUTTON_WIDTH);
		w.setOriginalHeight(BUTTON_HEIGHT);
		w.revalidate();
	}

	private void forgetButton()
	{
		buttonParent = null;
		buttonBackground = null;
		buttonBorder = null;
		buttonText = null;
		buttonHovered = false;
	}

	private static boolean isChildOf(Widget parent, Widget child)
	{
		Widget[] children = parent != null ? parent.getDynamicChildren() : null;
		if (children == null)
		{
			return false;
		}
		for (Widget c : children)
		{
			if (c == child)
			{
				return true;
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- filter

	private void applyFilter(Widget nameColumn, Map<String, MemberStatus> statuses, MemberListFilter mode)
	{
		// Name rows, by their original Y.
		List<Widget> names = textChildren(nameColumn);
		TreeSet<Integer> nameYs = new TreeSet<>();
		for (Widget w : names)
		{
			nameYs.add(originalY(w));
		}
		if (nameYs.isEmpty())
		{
			return;
		}

		int rowHeight = 0;
		Integer prev = null;
		for (int y : nameYs)
		{
			if (prev != null && (rowHeight == 0 || y - prev < rowHeight))
			{
				rowHeight = y - prev;
			}
			prev = y;
		}

		// Every row-sized child of the three columns, with its original Y.
		List<Widget> cells = new ArrayList<>();
		int top = Integer.MAX_VALUE;
		for (int columnId : COLUMNS)
		{
			Widget column = client.getWidget(columnId);
			Widget[] children = column != null ? column.getDynamicChildren() : null;
			if (children == null)
			{
				continue;
			}
			for (Widget w : children)
			{
				if (w == null || (rowHeight > 0 && w.getHeight() > rowHeight * 3 / 2))
				{
					continue; // full-height decorations are left alone
				}
				cells.add(w);
				top = Math.min(top, originalY(w));
			}
		}

		// Which rows to keep.
		Set<Integer> keepRows = new HashSet<>();
		for (Widget w : names)
		{
			MemberStatus s = statuses.get(ConfigText.normalize(originalText(w)));
			if (s != null && mode.keeps(s))
			{
				keepRows.add(rowOf(originalY(w), top, rowHeight));
			}
		}

		// Kept rows move up to close the gaps: row -> new row index.
		Map<Integer, Integer> newIndex = new HashMap<>();
		int maxRow = rowOf(nameYs.last(), top, rowHeight);
		int next = 0;
		for (int row = 0; row <= maxRow; row++)
		{
			if (keepRows.contains(row))
			{
				newIndex.put(row, next++);
			}
		}

		for (Widget w : cells)
		{
			int y = originalY(w);
			int row = rowOf(y, top, rowHeight);
			Integer idx = newIndex.get(row);
			LayoutState st = layoutState(w);
			if (idx == null)
			{
				apply(w, st, y, true);
			}
			else
			{
				apply(w, st, y - (row - idx) * rowHeight, st.hidden);
			}
		}

		int contentHeight = next * rowHeight;
		boolean scrollChanged = false;
		for (int id : SCROLL_CANDIDATES)
		{
			Widget w = client.getWidget(id);
			if (w == null)
			{
				continue;
			}
			ScrollState st = scrolls.get(w);
			if (st == null)
			{
				if (w.getScrollHeight() <= 0)
				{
					continue;
				}
				st = new ScrollState();
				st.height = w.getScrollHeight();
				st.appliedHeight = -1;
				scrolls.put(w, st);
			}
			if (st.appliedHeight != contentHeight || w.getScrollHeight() != contentHeight)
			{
				w.setScrollHeight(contentHeight);
				w.setScrollY(0);
				w.revalidateScroll();
				st.appliedHeight = contentHeight;
				scrollChanged = true;
			}
		}
		if (scrollChanged)
		{
			updateScrollbar();
		}
	}

	private static int rowOf(int y, int top, int rowHeight)
	{
		return rowHeight > 0 ? (y - top) / rowHeight : 0;
	}

	private LayoutState layoutState(Widget w)
	{
		return layouts.computeIfAbsent(w, k ->
		{
			LayoutState st = new LayoutState();
			st.y = k.getOriginalY();
			st.hidden = k.isSelfHidden();
			st.appliedY = st.y;
			st.appliedHidden = st.hidden;
			return st;
		});
	}

	private static void apply(Widget w, LayoutState st, int y, boolean hidden)
	{
		if (w.getOriginalY() != y || w.isSelfHidden() != hidden)
		{
			w.setOriginalY(y);
			w.setHidden(hidden);
			w.revalidate();
		}
		st.appliedY = y;
		st.appliedHidden = hidden;
	}

	private int originalY(Widget w)
	{
		LayoutState st = layouts.get(w);
		return st != null ? st.y : w.getOriginalY();
	}

	private void restoreLayout()
	{
		if (layouts.isEmpty() && scrolls.isEmpty())
		{
			return;
		}
		layouts.forEach((w, st) ->
		{
			w.setOriginalY(st.y);
			w.setHidden(st.hidden);
			w.revalidate();
		});
		layouts.clear();
		boolean scrollChanged = !scrolls.isEmpty();
		scrolls.forEach((w, st) ->
		{
			w.setScrollHeight(st.height);
			w.setScrollY(0);
			w.revalidateScroll();
		});
		scrolls.clear();
		if (scrollChanged)
		{
			updateScrollbar();
		}
	}

	private void updateScrollbar()
	{
		Widget container = client.getWidget(InterfaceID.ClansMembers.SCROLLCONTENTS);
		int containerId = container != null && container.getScrollHeight() > 0
			? InterfaceID.ClansMembers.SCROLLCONTENTS
			: InterfaceID.ClansMembers.NAME;
		if (client.getWidget(InterfaceID.ClansMembers.SCROLLBAR) != null)
		{
			client.runScript(ScriptID.UPDATE_SCROLLBAR, InterfaceID.ClansMembers.SCROLLBAR, containerId, 0);
		}
	}

	// ---------------------------------------------------------------- shared

	/**
	 * Drops remembered state for widgets the game has redrawn since we last touched them,
	 * so their new values are treated as the originals.
	 */
	private void forgetRedrawnWidgets()
	{
		texts.entrySet().removeIf(e ->
			e.getKey().getTextColor() != e.getValue().appliedColor
				|| !String.valueOf(e.getKey().getText()).equals(e.getValue().appliedText));
		layouts.entrySet().removeIf(e ->
			e.getKey().getOriginalY() != e.getValue().appliedY
				|| e.getKey().isSelfHidden() != e.getValue().appliedHidden);
		scrolls.entrySet().removeIf(e ->
			e.getValue().appliedHeight >= 0 && e.getKey().getScrollHeight() != e.getValue().appliedHeight);
	}

	private static List<Widget> textChildren(Widget parent)
	{
		Widget[] children = parent.getDynamicChildren();
		if (children == null)
		{
			return Collections.emptyList();
		}
		List<Widget> out = new ArrayList<>(children.length);
		for (Widget w : children)
		{
			if (w != null && w.getType() == WidgetType.TEXT)
			{
				out.add(w);
			}
		}
		return out;
	}
}
