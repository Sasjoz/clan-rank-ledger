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
	 * @param flagTooHigh     whether to report members whose rule rank is above what their time gives
	 */
	public static List<MemberStatus> evaluate(
		List<Member> members,
		List<RankRule> rules,
		Set<String> ignoredMembers,
		Set<String> ignoredRanks,
		Map<String, LocalDate> customDates,
		Map<String, Integer> titleToRankId,
		LocalDate today,
		boolean flagTooHigh)
	{
		List<MemberStatus> out = new ArrayList<>(members.size());
		for (Member m : members)
		{
			out.add(evaluate(m, rules, ignoredMembers, ignoredRanks, customDates, titleToRankId, today, flagTooHigh));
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
		LocalDate today,
		boolean flagTooHigh)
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

			b.state(stateFor(m, target, rules, titleToRankId, flagTooHigh));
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

	private static MemberStatus.State stateFor(Member m, RankRule target, List<RankRule> rules, Map<String, Integer> titleToRankId,
		boolean flagTooHigh)
	{
		// Only ranks from the rules can be "too high"; special ranks (Administrator, Maxed, ...) aren't time based.
		int currentIdx = indexOf(rules, m.getTitle());
		boolean onLadder = currentIdx >= 0;

		if (target == null)
		{
			return onLadder && flagTooHigh ? MemberStatus.State.TOO_HIGH : MemberStatus.State.TOO_NEW;
		}

		int cmp;
		Integer targetRankId = titleToRankId.get(ConfigText.normalize(target.getTitle()));
		if (targetRankId != null)
		{
			cmp = Integer.compare(m.getRankId(), targetRankId);
		}
		else if (onLadder)
		{
			// Target title isn't one this clan uses; fall back to the order in the rules.
			cmp = Integer.compare(currentIdx, indexOf(rules, target.getTitle()));
		}
		else
		{
			return MemberStatus.State.UNKNOWN_TARGET;
		}

		if (cmp < 0)
		{
			return MemberStatus.State.RANK_UP;
		}
		if (cmp > 0 && onLadder && flagTooHigh)
		{
			return MemberStatus.State.TOO_HIGH;
		}
		return MemberStatus.State.OK;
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
