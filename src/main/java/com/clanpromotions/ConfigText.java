package com.clanpromotions;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parsing and formatting of the plain-text config values.
 */
public final class ConfigText
{
	/** Format used everywhere dates are shown or typed: DD-MM-YYYY. */
	public static final String DATE_PATTERN = "DD-MM-YYYY";
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd-MM-uuuu");
	private static final DateTimeFormatter LENIENT_DMY = DateTimeFormatter.ofPattern("d-M-uuuu");

	private ConfigText()
	{
	}

	public static String formatDate(LocalDate date)
	{
		return date == null ? "" : DATE_FORMAT.format(date);
	}

	/**
	 * Parses DD-MM-YYYY (also with . or / separators and without leading zeros).
	 * YYYY-MM-DD is accepted too so older settings keep working.
	 *
	 * @throws DateTimeParseException if the text isn't a valid date
	 */
	public static LocalDate parseDate(String text)
	{
		if (text == null)
		{
			throw new DateTimeParseException("No date", "", 0);
		}
		String t = text.trim().replace('.', '-').replace('/', '-');
		if (t.matches("\\d{4}-\\d{1,2}-\\d{1,2}"))
		{
			String[] p = t.split("-");
			return LocalDate.of(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
		}
		return LocalDate.parse(t, LENIENT_DMY);
	}

	/**
	 * Normalises a player name or rank title so it can be compared. OSRS treats
	 * spaces, underscores, hyphens and non-breaking spaces in names as equal.
	 */
	public static String normalize(String s)
	{
		if (s == null)
		{
			return "";
		}
		return s.replaceAll("<[^>]*>", "")
			.replace(' ', ' ')
			.replace('_', ' ')
			.replace('-', ' ')
			.trim()
			.replaceAll("\\s+", " ")
			.toLowerCase(Locale.ROOT);
	}

	/**
	 * Parses rules such as "30=Captain", one per line (commas also work).
	 * Invalid lines are skipped. The result is sorted by days ascending.
	 */
	public static List<RankRule> parseRules(String text)
	{
		List<RankRule> rules = new ArrayList<>();
		for (String line : splitEntries(text))
		{
			int eq = line.indexOf('=');
			if (eq <= 0)
			{
				continue;
			}
			String title = line.substring(eq + 1).trim();
			if (title.isEmpty())
			{
				continue;
			}
			try
			{
				int days = Integer.parseInt(line.substring(0, eq).trim());
				if (days >= 0)
				{
					rules.add(new RankRule(days, title));
				}
			}
			catch (NumberFormatException ignored)
			{
				// skip invalid line
			}
		}
		rules.sort(Comparator.comparingInt(RankRule::getDays));
		return rules;
	}

	public static String formatRules(List<RankRule> rules)
	{
		StringBuilder sb = new StringBuilder();
		for (RankRule r : rules)
		{
			if (sb.length() > 0)
			{
				sb.append('\n');
			}
			sb.append(r.getDays()).append('=').append(r.getTitle());
		}
		return sb.toString();
	}

	/**
	 * Parses a comma or newline separated list, keeping the original spelling and order and
	 * dropping duplicates (compared by {@link #normalize}).
	 */
	public static List<String> parseList(String text)
	{
		Map<String, String> byKey = new LinkedHashMap<>();
		for (String entry : splitEntries(text))
		{
			byKey.putIfAbsent(normalize(entry), entry);
		}
		return new ArrayList<>(byKey.values());
	}

	public static Set<String> normalizedSet(Collection<String> values)
	{
		Set<String> out = new LinkedHashSet<>();
		for (String v : values)
		{
			String n = normalize(v);
			if (!n.isEmpty())
			{
				out.add(n);
			}
		}
		return out;
	}

	public static String formatList(Collection<String> values)
	{
		return String.join("\n", values);
	}

	/**
	 * Parses "name=DD-MM-YYYY" lines. Keys keep the original spelling; invalid lines are skipped.
	 */
	public static Map<String, LocalDate> parseDates(String text)
	{
		Map<String, LocalDate> out = new LinkedHashMap<>();
		if (text == null)
		{
			return out;
		}
		for (String raw : text.split("\\r?\\n"))
		{
			String line = raw.trim();
			int eq = line.lastIndexOf('=');
			if (eq <= 0)
			{
				continue;
			}
			String name = line.substring(0, eq).trim();
			try
			{
				out.put(name, parseDate(line.substring(eq + 1)));
			}
			catch (DateTimeException ignored)
			{
				// skip invalid line
			}
		}
		return out;
	}

	public static Map<String, LocalDate> normalizedDates(Map<String, LocalDate> dates)
	{
		Map<String, LocalDate> out = new LinkedHashMap<>();
		dates.forEach((name, date) -> out.put(normalize(name), date));
		return out;
	}

	public static String formatDates(Map<String, LocalDate> dates)
	{
		StringBuilder sb = new StringBuilder();
		dates.forEach((name, date) ->
		{
			if (sb.length() > 0)
			{
				sb.append('\n');
			}
			sb.append(name).append('=').append(formatDate(date));
		});
		return sb.toString();
	}

	private static List<String> splitEntries(String text)
	{
		List<String> out = new ArrayList<>();
		if (text == null)
		{
			return out;
		}
		for (String part : text.split("[,\\r\\n]+"))
		{
			String t = part.trim();
			if (!t.isEmpty())
			{
				out.add(t);
			}
		}
		return out;
	}
}
