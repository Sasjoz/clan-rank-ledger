package com.clanrankledger;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.clan.ClanMember;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@Slf4j
@PluginDescriptor(
	name = "Clan Rank Ledger",
	description = "Shows which clan members are due a rank up based on how long they have been in the clan",
	tags = {"clan", "rank", "promotion", "members", "join date", "staff"}
)
public class ClanRankLedgerPlugin extends Plugin
{
	private static final int MAX_RANK_ID = 127;
	/** How long to wait for clan data after logging in before giving up (not in a clan). */
	private static final int LOGIN_CHECK_TICKS = 50;
	private static final int LOGIN_CHECK_MAX_NAMES = 5;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ClanRankLedgerConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private Gson gson;

	@Inject
	private ChatMessageManager chatMessageManager;

	/** True after the login screen was seen, until the next time we're logged in. */
	private boolean awaitingLogin;
	/** Ticks left to print the login summary, or 0 if none is pending. */
	private int loginCheckTicks;

	private ClanRankLedgerPanel panel;
	private NavigationButton navButton;

	/** Latest evaluation, keyed by normalized member name. Written on the client thread. */
	private volatile Map<String, MemberStatus> statusByName = Collections.emptyMap();
	private volatile String clanName;

	@Inject
	private MemberListDecorator memberListDecorator;

	private boolean memberListDirty;

	@Provides
	ClanRankLedgerConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(ClanRankLedgerConfig.class);
	}

	@Override
	protected void startUp()
	{
		memberListDecorator.setToggleHandler(() ->
		{
			MemberListFilter next = MemberListFilter.values()[(config.memberListFilter().ordinal() + 1) % MemberListFilter.values().length];
			if (next == MemberListFilter.TOO_HIGH && !config.flagTooHigh())
			{
				next = MemberListFilter.ALL;
			}
			configManager.setConfiguration(ClanRankLedgerConfig.GROUP, ClanRankLedgerConfig.MEMBER_LIST_FILTER, next);
			memberListDirty = true;
		});
		panel = new ClanRankLedgerPanel(this);
		navButton = NavigationButton.builder()
			.tooltip("Clan Rank Ledger")
			.icon(createIcon())
			.priority(8)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		awaitingLogin = client.getGameState() != GameState.LOGGED_IN;
		refresh();
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		navButton = null;
		panel = null;
		statusByName = Collections.emptyMap();
		clientThread.invokeLater(memberListDecorator::restore);
	}

	// ---------------------------------------------------------------- events

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN)
		{
			statusByName = Collections.emptyMap();
			clanName = null;
			loginCheckTicks = 0;
			pushToPanel(Collections.emptyList(), "Log in to load your clan.");
		}
		if (state == GameState.LOGIN_SCREEN)
		{
			awaitingLogin = true;
		}
		else if (state == GameState.LOGGED_IN && awaitingLogin)
		{
			// First LOGGED_IN after the login screen; world hops, reconnects and loading screens don't pass it.
			awaitingLogin = false;
			if (config.loginReminder())
			{
				loginCheckTicks = LOGIN_CHECK_TICKS;
			}
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (loginCheckTicks <= 0)
		{
			return;
		}
		loginCheckTicks--;
		if (client.getClanSettings() != null)
		{
			// Clan data has arrived; refreshOnClientThread prints the summary.
			refreshOnClientThread();
		}
	}

	@Subscribe
	public void onClanChannelChanged(ClanChannelChanged event)
	{
		refresh();
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() == InterfaceID.CLANS_MEMBERS)
		{
			// The settings are up to date whenever the Member list is opened.
			refresh();
		}
	}

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event)
	{
		// The Member list is redrawn by scripts on sort, filter and search; re-apply afterwards.
		memberListDirty = true;
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		if (memberListDirty)
		{
			memberListDirty = false;
			memberListDecorator.update(statusByName);
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (ClanRankLedgerConfig.GROUP.equals(event.getGroup()))
		{
			refresh();
		}
	}

	// ---------------------------------------------------------------- evaluation

	/** Re-reads the clan from the game and re-evaluates everyone. Safe to call from any thread. */
	public void refresh()
	{
		clientThread.invokeLater(this::refreshOnClientThread);
	}

	private void refreshOnClientThread()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			pushToPanel(Collections.emptyList(), "Log in to load your clan.");
			return;
		}

		ClanSettings settings = client.getClanSettings();
		if (settings == null)
		{
			statusByName = Collections.emptyMap();
			clanName = null;
			pushToPanel(Collections.emptyList(), "Clan not loaded. Join your clan chat or open the clan Member list.");
			return;
		}

		Map<String, Integer> titleToRankId = new HashMap<>();
		for (int id = 0; id <= MAX_RANK_ID; id++)
		{
			ClanTitle title = settings.titleForRank(new ClanRank(id));
			if (title != null && title.getName() != null && !title.getName().isEmpty())
			{
				titleToRankId.putIfAbsent(ConfigText.normalize(title.getName()), id);
			}
		}

		List<RankCalculator.Member> members = settings.getMembers().stream()
			.filter(m -> m != null && m.getName() != null)
			.map(m -> toMember(settings, m))
			.collect(Collectors.toList());

		List<MemberStatus> results = RankCalculator.evaluate(
			members,
			ConfigText.parseRules(config.rankRules()),
			ConfigText.normalizedSet(ConfigText.parseList(config.ignoredMembers())),
			ConfigText.normalizedSet(ConfigText.parseList(config.ignoredRanks())),
			ConfigText.normalizedDates(ConfigText.parseDates(config.joinDateOverrides())),
			titleToRankId,
			LocalDate.now(),
			config.flagTooHigh());

		Map<String, MemberStatus> byName = new HashMap<>();
		for (MemberStatus s : results)
		{
			byName.put(ConfigText.normalize(s.getName()), s);
		}
		statusByName = byName;
		clanName = settings.getName();
		memberListDirty = true;

		pushToPanel(results, null);

		if (loginCheckTicks > 0)
		{
			loginCheckTicks = 0;
			printLoginSummary(results);
		}
	}

	private void printLoginSummary(List<MemberStatus> results)
	{
		List<MemberStatus> rankUps = results.stream()
			.filter(MemberStatus::needsRankUp)
			.sorted((a, b) -> Long.compare(b.getDays(), a.getDays()))
			.collect(Collectors.toList());

		Color text = config.loginMessageColor();
		Color names = config.loginNameColor();
		ChatMessageBuilder msg = new ChatMessageBuilder().append(text, "Clan Rank Ledger: ");
		if (rankUps.isEmpty())
		{
			msg.append(text, "No members need a rank up.");
		}
		else
		{
			msg.append(text, (rankUps.size() == 1 ? "1 member needs" : rankUps.size() + " members need") + " a rank up: ");
			for (int i = 0; i < rankUps.size() && i < LOGIN_CHECK_MAX_NAMES; i++)
			{
				MemberStatus s = rankUps.get(i);
				if (i > 0)
				{
					msg.append(text, ", ");
				}
				msg.append(names, s.getName())
					.append(text, " (" + s.getTargetTitle() + ")");
			}
			if (rankUps.size() > LOGIN_CHECK_MAX_NAMES)
			{
				msg.append(text, " and " + (rankUps.size() - LOGIN_CHECK_MAX_NAMES) + " more");
			}
			msg.append(text, ".");
		}

		long tooHigh = results.stream().filter(MemberStatus::isRankTooHigh).count();
		if (tooHigh > 0)
		{
			msg.append(text, " ")
				.append(names, String.valueOf(tooHigh))
				.append(text, (tooHigh == 1 ? " member is" : " members are") + " ranked higher than expected.");
		}

		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.GAMEMESSAGE)
			.runeLiteFormattedMessage(msg.build())
			.build());
	}

	private static RankCalculator.Member toMember(ClanSettings settings, ClanMember m)
	{
		ClanRank rank = m.getRank();
		int rankId = rank != null ? rank.getRank() : -1;
		ClanTitle title = rank != null ? settings.titleForRank(rank) : null;
		String titleName = title != null && title.getName() != null ? title.getName() : "Rank " + rankId;
		return new RankCalculator.Member(m.getName().replace(' ', ' '), titleName, rankId, m.getJoinDate());
	}

	private void pushToPanel(List<MemberStatus> results, String message)
	{
		ClanRankLedgerPanel p = panel;
		if (p == null)
		{
			return;
		}
		String name = clanName;
		SwingUtilities.invokeLater(() -> p.update(name, results, message));
	}

	// ---------------------------------------------------------------- actions used by the panel

	public void setIgnored(String name, boolean ignored)
	{
		List<String> list = ConfigText.parseList(config.ignoredMembers());
		String key = ConfigText.normalize(name);
		list.removeIf(n -> ConfigText.normalize(n).equals(key));
		if (ignored)
		{
			list.add(name);
		}
		configManager.setConfiguration(ClanRankLedgerConfig.GROUP, ClanRankLedgerConfig.IGNORED_MEMBERS, ConfigText.formatList(list));
	}

	public void setIgnoredRank(String title, boolean ignored)
	{
		List<String> list = ConfigText.parseList(config.ignoredRanks());
		String key = ConfigText.normalize(title);
		list.removeIf(n -> ConfigText.normalize(n).equals(key));
		if (ignored)
		{
			list.add(title);
		}
		configManager.setConfiguration(ClanRankLedgerConfig.GROUP, ClanRankLedgerConfig.IGNORED_RANKS, String.join(", ", list));
	}

	/** @param date the custom join date, or null to go back to the in-game date */
	public void setCustomJoinDate(String name, LocalDate date)
	{
		Map<String, LocalDate> dates = ConfigText.parseDates(config.joinDateOverrides());
		String key = ConfigText.normalize(name);
		dates.keySet().removeIf(n -> ConfigText.normalize(n).equals(key));
		if (date != null)
		{
			dates.put(name, date);
		}
		configManager.setConfiguration(ClanRankLedgerConfig.GROUP, ClanRankLedgerConfig.JOIN_DATE_OVERRIDES, ConfigText.formatDates(dates));
	}

	public String createShareCode()
	{
		SharedSettings s = new SharedSettings();
		s.setClan(clanName);
		s.setRankRules(ConfigText.formatRules(ConfigText.parseRules(config.rankRules())));
		s.setIgnoredRanks(ConfigText.parseList(config.ignoredRanks()));
		s.setIgnoredMembers(ConfigText.parseList(config.ignoredMembers()));
		Map<String, String> dates = new LinkedHashMap<>();
		ConfigText.parseDates(config.joinDateOverrides()).forEach((n, d) -> dates.put(n, d.toString()));
		s.setJoinDates(dates);
		return s.encode(gson);
	}

	public SharedSettings readShareCode(String text)
	{
		return SharedSettings.decode(gson, text);
	}

	/**
	 * @param replace true to replace all local settings, false to merge (imported values win on conflicts)
	 */
	public void applyShareCode(SharedSettings s, boolean replace)
	{
		Set<String> ignoredRanks = new LinkedHashSet<>(replace ? Collections.emptyList() : ConfigText.parseList(config.ignoredRanks()));
		ignoredRanks.addAll(s.getIgnoredRanks());

		Set<String> ignoredMembers = new LinkedHashSet<>(replace ? Collections.emptyList() : ConfigText.parseList(config.ignoredMembers()));
		ignoredMembers.addAll(s.getIgnoredMembers());

		Map<String, LocalDate> dates = replace ? new LinkedHashMap<>() : ConfigText.parseDates(config.joinDateOverrides());
		s.getJoinDates().forEach((name, value) ->
		{
			try
			{
				LocalDate d = ConfigText.parseDate(value);
				String key = ConfigText.normalize(name);
				dates.keySet().removeIf(n -> ConfigText.normalize(n).equals(key));
				dates.put(name, d);
			}
			catch (DateTimeException ignored)
			{
				// skip invalid entry
			}
		});

		if (s.getRankRules() != null && !ConfigText.parseRules(s.getRankRules()).isEmpty())
		{
			configManager.setConfiguration(ClanRankLedgerConfig.GROUP, ClanRankLedgerConfig.RANK_RULES, s.getRankRules());
		}
		configManager.setConfiguration(ClanRankLedgerConfig.GROUP, ClanRankLedgerConfig.IGNORED_RANKS,
			String.join(", ", ConfigText.parseList(String.join("\n", ignoredRanks))));
		configManager.setConfiguration(ClanRankLedgerConfig.GROUP, ClanRankLedgerConfig.IGNORED_MEMBERS,
			ConfigText.formatList(ConfigText.parseList(String.join("\n", ignoredMembers))));
		configManager.setConfiguration(ClanRankLedgerConfig.GROUP, ClanRankLedgerConfig.JOIN_DATE_OVERRIDES, ConfigText.formatDates(dates));
	}

	// ---------------------------------------------------------------- misc

	private static BufferedImage createIcon()
	{
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(new Color(0xFF981F));
		g.drawPolyline(new int[]{3, 8, 13}, new int[]{8, 3, 8}, 3);
		g.drawPolyline(new int[]{3, 8, 13}, new int[]{13, 8, 13}, 3);
		g.dispose();
		return img;
	}
}
