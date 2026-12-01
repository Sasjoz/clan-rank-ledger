package com.clanrankledger;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Value;

/**
 * Pure rank-up logic, independent of the game client so it can be unit tested.
 */
public final class RankCalculator
{
	/** A clan member as read from the game. */
	@Value
	public static class Member
	{
		String name;
		String title;
		int rankId;
		LocalDate joinDate;
	}

	private RankCalculator()
	{
	}

	/**
	 * @param rules           rules sorted by days ascending
	 * @param ignoredMembers  normalized member names
	 * @param ignoredRanks    normalized rank titles
	 * @param customDates     normalized member name -> custom join date
	 * @param titleToRankId   normalized title -> clan rank id, for titles this clan uses
	 */
	public static List<MemberStatus> evaluate(
		List<Member> members,
		List<RankRule> rules,
		Set<String> ignoredMembers,
		Set<String> ignoredRanks,
		Map<String, LocalDate> customDates,
		Map<String, Integer> titleToRankId,
		LocalDate today)
	{
		List<MemberStatus> out = new ArrayList<>(members.size());
		for (Member m : members)
		{
			out.add(evaluate(m, rules, ignoredMembers, ignoredRanks, customDates, titleToRankId, today));
		}
		return out;
	}

	static MemberStatus evaluate(
		Member m,
		List<RankRule> rules,
		Set<String> ignoredMembers,
		Set<String> ignoredRanks,
		Map<String, LocalDate> customDates,
		Map<String, Integer> titleToRankId,
		LocalDate today)
	{
		String key = ConfigText.normalize(m.getName());
		LocalDate custom = customDates.get(key);
		LocalDate joinDate = custom != null ? custom : m.getJoinDate();

		MemberStatus.MemberStatusBuilder b = MemberStatus.builder()
			.name(m.getName())
			.currentTitle(m.getTitle())
			.currentRankId(m.getRankId())
			.joinDate(joinDate)
			.customJoinDate(custom != null)
			.days(-1)
			.daysUntilNext(-1);

		if (joinDate != null)
		{
			long days = Math.max(0, ChronoUnit.DAYS.between(joinDate, today));
			b.days(days);

			RankRule target = null;
			RankRule next = null;
			for (RankRule r : rules)
			{
				if (r.getDays() <= days)
				{
					target = r;
				}
				else
				{
					next = r;
					break;
				}
			}
			if (target != null)
			{
				b.targetTitle(target.getTitle());
			}
			if (next != null)
			{
				b.nextTitle(next.getTitle()).daysUntilNext(next.getDays() - days);
			}

			b.state(stateFor(m, target, rules, titleToRankId));
		}
		else
		{
			b.state(MemberStatus.State.NO_JOIN_DATE);
		}

		// Ignores win over everything else, but the date info above is still shown.
		if (ignoredMembers.contains(key))
		{
			b.state(MemberStatus.State.IGNORED_MEMBER);
		}
		else if (ignoredRanks.contains(ConfigText.normalize(m.getTitle())))
		{
			b.state(MemberStatus.State.IGNORED_RANK);
		}
		return b.build();
	}

	private static MemberStatus.State stateFor(Member m, RankRule target, List<RankRule> rules, Map<String, Integer> titleToRankId)
	{
		if (target == null)
		{
			return MemberStatus.State.TOO_NEW;
		}

		Integer targetRankId = titleToRankId.get(ConfigText.normalize(target.getTitle()));
		if (targetRankId != null)
		{
			return m.getRankId() < targetRankId ? MemberStatus.State.RANK_UP : MemberStatus.State.OK;
		}

		// Target title isn't one this clan uses; fall back to the order in the rules
		// if the member's current title is part of them.
		int currentIdx = indexOf(rules, m.getTitle());
		int targetIdx = indexOf(rules, target.getTitle());
		if (currentIdx >= 0)
		{
			return currentIdx < targetIdx ? MemberStatus.State.RANK_UP : MemberStatus.State.OK;
		}
		return MemberStatus.State.UNKNOWN_TARGET;
	}

	private static int indexOf(List<RankRule> rules, String title)
	{
		String n = ConfigText.normalize(title);
		for (int i = 0; i < rules.size(); i++)
		{
			if (ConfigText.normalize(rules.get(i).getTitle()).equals(n))
			{
				return i;
			}
		}
		return -1;
	}
}
