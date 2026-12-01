package com.clanrankledger;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** What the in-game clan Member list shows; switched with the button in the interface. */
@Getter
@AllArgsConstructor
public enum MemberListFilter
{
	ALL("Showing: All"),
	/** Members due a rank up and members ranked higher than expected. */
	RANK_UPS("Showing: Rank-ups");

	private final String buttonText;

	boolean keeps(MemberStatus s)
	{
		return this == ALL || s.needsAttention();
	}
}
