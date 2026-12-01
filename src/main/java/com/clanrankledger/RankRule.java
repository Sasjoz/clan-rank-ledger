package com.clanrankledger;

import lombok.Value;

/**
 * A member who has been in the clan for at least {@code days} days should have {@code title}.
 */
@Value
public class RankRule
{
	int days;
	String title;

	@Override
	public String toString()
	{
		return days + "=" + title;
	}
}
