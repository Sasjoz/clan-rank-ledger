package com.clanrankledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.util.Arrays;
import org.junit.Test;

public class SharedSettingsTest
{
	private final Gson gson = new Gson();

	@Test
	public void roundTrip()
	{
		SharedSettings s = new SharedSettings();
		s.setClan("Kermaperseet");
		s.setRankRules(ClanRankLedgerConfig.DEFAULT_RULES);
		s.setIgnoredRanks(Arrays.asList("Wrath", "Justiciar"));
		s.setIgnoredMembers(Arrays.asList("0nyXi"));
		s.getJoinDates().put("Alch Ayda", "2024-02-03");

		String code = s.encode(gson);
		assertTrue(code.startsWith(SharedSettings.PREFIX));

		// Survives being pasted with surrounding text and line breaks.
		SharedSettings back = SharedSettings.decode(gson, "here you go:\n" + code.substring(0, 20) + "\n" + code.substring(20));
		assertEquals(s, back);
	}

	@Test(expected = IllegalArgumentException.class)
	public void rejectsGarbage()
	{
		SharedSettings.decode(gson, "CRU1:notvalid!!");
	}
}
