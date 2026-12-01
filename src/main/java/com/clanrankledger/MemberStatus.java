package com.clanrankledger;

import java.time.LocalDate;
import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class MemberStatus
{
	public enum State
	{
		/** Member has been around long enough for a higher rank. */
		RANK_UP,
		/** Member's rank matches what the rules ask for. */
		OK,
		/** Member has a rank from the rules that is above what their time in the clan gives. */
		TOO_HIGH,
		/** Member has not reached the first rule yet. */
		TOO_NEW,
		/** Member is on the ignore list. */
		IGNORED_MEMBER,
		/** Member's rank is on the ignored ranks list. */
		IGNORED_RANK,
		/** No join date is known for this member and no custom date is set. */
		NO_JOIN_DATE,
		/** The target rank title from the rules is not used by this clan. */
		UNKNOWN_TARGET,
	}

	String name;
	String currentTitle;
	int currentRankId;
	/** Effective join date (custom date if set, otherwise the in-game one). */
	LocalDate joinDate;
	boolean customJoinDate;
	long days;
	/** Rank the rules say the member should have, or null. */
	String targetTitle;
	/** Next rank in the rules after {@link #targetTitle}, or null. */
	String nextTitle;
	long daysUntilNext;
	State state;

	public boolean needsRankUp()
	{
		return state == State.RANK_UP;
	}

	public boolean isRankTooHigh()
	{
		return state == State.TOO_HIGH;
	}

	/** Rank up or ranked higher than expected. */
	public boolean needsAttention()
	{
		return needsRankUp() || isRankTooHigh();
	}

	public boolean isIgnored()
	{
		return state == State.IGNORED_MEMBER || state == State.IGNORED_RANK;
	}
}
