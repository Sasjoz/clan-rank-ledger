package com.clanrankledger;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

@ConfigGroup(ClanRankLedgerConfig.GROUP)
public interface ClanRankLedgerConfig extends Config
{
	// Kept from the plugin's original name so existing settings are not lost.
	String GROUP = "clanrankup";

	String RANK_RULES = "rankRules";
	String IGNORED_RANKS = "ignoredRanks";
	String IGNORED_MEMBERS = "ignoredMembers";
	String JOIN_DATE_OVERRIDES = "joinDateOverrides";
	String MEMBER_LIST_FILTER = "memberListFilter";

	String DEFAULT_RULES = "3=Corporal\n"
		+ "7=Sergeant\n"
		+ "14=Lieutenant\n"
		+ "30=Captain\n"
		+ "60=General\n"
		+ "120=Officer\n"
		+ "180=Commander\n"
		+ "270=Colonel\n"
		+ "365=Brigadier\n"
		+ "540=Admiral";

	@ConfigItem(
		keyName = "loginReminder",
		name = "Rank-up check on login",
		description = "After logging in, say in chat how many members need a rank up",
		position = -2
	)
	default boolean loginReminder()
	{
		return true;
	}

	@ConfigItem(
		keyName = "loginMessageColor",
		name = "Login message colour",
		description = "Colour of the rank-up message shown after logging in",
		position = -1
	)
	default Color loginMessageColor()
	{
		return new Color(0xFFFF00);
	}

	@ConfigItem(
		keyName = "loginNameColor",
		name = "Login name colour",
		description = "Colour of member names in the rank-up message shown after logging in",
		position = -1
	)
	default Color loginNameColor()
	{
		return new Color(0xFF69B4);
	}

	@ConfigSection(
		name = "Rank rules",
		description = "Which rank a member should have after a number of days in the clan",
		position = 0
	)
	String rulesSection = "rulesSection";

	@ConfigSection(
		name = "Members",
		description = "Ignored members and custom join dates",
		position = 1
	)
	String membersSection = "membersSection";

	@ConfigSection(
		name = "Member list highlight",
		description = "How members needing a rank up are shown in the in-game clan Member list",
		position = 2
	)
	String highlightSection = "highlightSection";

	@ConfigItem(
		keyName = RANK_RULES,
		name = "Rank rules",
		description = "One rule per line in the form days=Rank title, e.g. 30=Captain",
		section = rulesSection,
		position = 0
	)
	default String rankRules()
	{
		return DEFAULT_RULES;
	}

	@ConfigItem(
		keyName = "flagTooHigh",
		name = "Flag ranks higher than expected",
		description = "Also show members whose rank from the rules is above what their time in the clan gives, e.g. a General after 20 days",
		section = rulesSection,
		position = 2
	)
	default boolean flagTooHigh()
	{
		return true;
	}

	@ConfigItem(
		keyName = IGNORED_RANKS,
		name = "Ignored ranks",
		description = "Rank titles that are never suggested for a rank up (comma or line separated), e.g. Wrath, Justiciar",
		section = rulesSection,
		position = 1
	)
	default String ignoredRanks()
	{
		return "";
	}

	@ConfigItem(
		keyName = IGNORED_MEMBERS,
		name = "Ignored members",
		description = "Member names that are never suggested for a rank up (one per line)",
		section = membersSection,
		position = 0
	)
	default String ignoredMembers()
	{
		return "";
	}

	@ConfigItem(
		keyName = JOIN_DATE_OVERRIDES,
		name = "Custom join dates",
		description = "Overrides the in-game join date, one per line in the form name=DD-MM-YYYY, e.g. Alch Ayda=14-03-2025",
		section = membersSection,
		position = 1
	)
	default String joinDateOverrides()
	{
		return "";
	}

	@ConfigItem(
		keyName = "highlightMemberList",
		name = "Highlight in Member list",
		description = "Colour the names of members who need a rank up in the clan Member list interface",
		section = highlightSection,
		position = 0
	)
	default boolean highlightMemberList()
	{
		return true;
	}

	@ConfigItem(
		keyName = "highlightColor",
		name = "Highlight colour",
		description = "Colour used for members who need a rank up",
		section = highlightSection,
		position = 1
	)
	default Color highlightColor()
	{
		return new Color(0x3CFF3C);
	}

	@ConfigItem(
		keyName = "showTargetRank",
		name = "Show target rank",
		description = "Show the rank the member should get next to their current rank, e.g. Captain -> General",
		section = highlightSection,
		position = 3
	)
	default boolean showTargetRank()
	{
		return true;
	}

	@ConfigItem(
		keyName = "tooHighColor",
		name = "Higher than expected colour",
		description = "Colour used for members whose rank is higher than their time in the clan gives",
		section = highlightSection,
		position = 2
	)
	default Color tooHighColor()
	{
		return new Color(0xFF0000);
	}

	@ConfigItem(
		keyName = MEMBER_LIST_FILTER,
		name = "Member list filter",
		description = "Cycled with the button in the clan Member list",
		hidden = true
	)
	default MemberListFilter memberListFilter()
	{
		return MemberListFilter.ALL;
	}
}
