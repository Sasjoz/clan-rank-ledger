package com.clanrankledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class RankCalculatorTest
{
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
	private static final List<RankRule> RULES = ConfigText.parseRules(ClanRankLedgerConfig.DEFAULT_RULES);
	private static final Map<String, Integer> TITLES = new HashMap<>();

	static
	{
		TITLES.put("recruit", 0);
		TITLES.put("corporal", 1);
		TITLES.put("sergeant", 2);
		TITLES.put("lieutenant", 3);
		TITLES.put("captain", 4);
		TITLES.put("general", 5);
		TITLES.put("wrath", 6);
	}

	private static MemberStatus eval(String name, String title, LocalDate joined, Set<String> ignoredMembers,
		Set<String> ignoredRanks, Map<String, LocalDate> custom)
	{
		RankCalculator.Member m = new RankCalculator.Member(name, title, TITLES.getOrDefault(title.toLowerCase(), 0), joined);
		return RankCalculator.evaluate(m, RULES, ignoredMembers, ignoredRanks, custom, TITLES, TODAY, true);
	}

	private static MemberStatus eval(String name, String title, LocalDate joined)
	{
		return eval(name, title, joined, Collections.emptySet(), Collections.emptySet(), Collections.emptyMap());
	}

	@Test
	public void rankUpWhenDue()
	{
		MemberStatus s = eval("Orja", "Lieutenant", TODAY.minusDays(30));
		assertEquals(MemberStatus.State.RANK_UP, s.getState());
		assertEquals("Captain", s.getTargetTitle());
		assertEquals("General", s.getNextTitle());
		assertEquals(30, s.getDaysUntilNext());
	}

	@Test
	public void okWhenAtTarget()
	{
		assertEquals(MemberStatus.State.OK, eval("a", "Captain", TODAY.minusDays(31)).getState());
	}

	@Test
	public void tooHighWhenRuleRankAboveTarget()
	{
		MemberStatus s = eval("a", "General", TODAY.minusDays(31));
		assertEquals(MemberStatus.State.TOO_HIGH, s.getState());
		assertEquals("Captain", s.getTargetTitle());
		// Ranked before reaching the first rule.
		MemberStatus early = eval("b", "Sergeant", TODAY.minusDays(1));
		assertEquals(MemberStatus.State.TOO_HIGH, early.getState());
		assertNull(early.getTargetTitle());
	}

	@Test
	public void specialRanksAreNeverTooHigh()
	{
		// Wrath isn't one of the rule ranks, so a high rank there isn't about time in the clan.
		assertEquals(MemberStatus.State.OK, eval("a", "Wrath", TODAY.minusDays(31)).getState());
		assertEquals(MemberStatus.State.TOO_NEW, eval("b", "Wrath", TODAY.minusDays(1)).getState());
	}

	@Test
	public void tooHighCanBeTurnedOff()
	{
		RankCalculator.Member m = new RankCalculator.Member("a", "General", 5, TODAY.minusDays(31));
		assertEquals(MemberStatus.State.OK, RankCalculator.evaluate(m, RULES, Collections.emptySet(), Collections.emptySet(),
			Collections.emptyMap(), TITLES, TODAY, false).getState());
	}

	@Test
	public void tooNew()
	{
		MemberStatus s = eval("a", "Recruit", TODAY.minusDays(1));
		assertEquals(MemberStatus.State.TOO_NEW, s.getState());
		assertNull(s.getTargetTitle());
		assertEquals(2, s.getDaysUntilNext());
	}

	@Test
	public void ignores()
	{
		assertEquals(MemberStatus.State.IGNORED_MEMBER, eval("Alch Ayda", "Recruit", TODAY.minusDays(100),
			Collections.singleton("alch ayda"), Collections.emptySet(), Collections.emptyMap()).getState());
		assertEquals(MemberStatus.State.IGNORED_RANK, eval("x", "Wrath", TODAY.minusDays(1000),
			Collections.emptySet(), Collections.singleton("wrath"), Collections.emptyMap()).getState());
	}

	@Test
	public void customJoinDateWins()
	{
		MemberStatus s = eval("Alch_Ayda", "Recruit", TODAY.minusDays(100), Collections.emptySet(), Collections.emptySet(),
			Collections.singletonMap("alch ayda", TODAY.minusDays(2)));
		assertEquals(MemberStatus.State.TOO_NEW, s.getState());
		assertEquals(true, s.isCustomJoinDate());
	}

	@Test
	public void noJoinDate()
	{
		assertEquals(MemberStatus.State.NO_JOIN_DATE, eval("a", "Recruit", null).getState());
	}

	@Test
	public void unknownTargetFallsBackToRuleOrder()
	{
		// "Officer" isn't in TITLES; a Lieutenant at 120 days is still behind it in the rules.
		assertEquals(MemberStatus.State.RANK_UP, eval("a", "Lieutenant", TODAY.minusDays(130)).getState());
		// A Recruit isn't part of the rules at all, so we can't tell.
		assertEquals(MemberStatus.State.UNKNOWN_TARGET, eval("a", "Recruit", TODAY.minusDays(130)).getState());
	}

	@Test
	public void parsing()
	{
		assertEquals(10, RULES.size());
		assertEquals(3, RULES.get(0).getDays());
		assertEquals(2, ConfigText.parseList("Wrath, justiciar\nwrath").size());
		assertEquals(LocalDate.of(2024, 1, 5), ConfigText.parseDates("Some Name=2024-01-05\nbad=line").get("Some Name"));
		assertEquals(LocalDate.of(2025, 3, 14), ConfigText.parseDate("14-03-2025"));
		assertEquals(LocalDate.of(2025, 3, 4), ConfigText.parseDate("4.3.2025"));
		assertEquals(LocalDate.of(2025, 3, 14), ConfigText.parseDate("2025-03-14"));
		assertEquals("04-03-2025", ConfigText.formatDate(LocalDate.of(2025, 3, 4)));
		assertEquals("A=14-03-2025", ConfigText.formatDates(ConfigText.parseDates("A=2025-03-14")));
		assertEquals("alch ayda", ConfigText.normalize("<col=ff0000>Alch Ayda</col>"));
	}
}
