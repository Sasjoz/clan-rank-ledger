package com.clanrankledger;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** What the in-game clan Member list shows; cycled with the button in the interface. */
@Getter
@AllArgsConstructor
public enum MemberListFilter
{
	ALL("Showing: All"),
	RANK_UPS("Showing: Rank-ups"),
	TOO_HIGH("Showing: Too high");

	private final String buttonText;

	boolean keeps(MemberStatus s)
	{
		switch (this)
		{
			case RANK_UPS:
				return s.needsRankUp();
			case TOO_HIGH:
				return s.isRankTooHigh();
			default:
				return true;
		}
	}
}
