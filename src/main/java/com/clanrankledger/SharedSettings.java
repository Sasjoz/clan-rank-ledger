package com.clanrankledger;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import lombok.Data;

/**
 * Settings that can be shared between staff members as a single copy/paste code.
 * The code is gzipped JSON encoded with Base64 so it fits in a Discord message.
 */
@Data
public class SharedSettings
{
	public static final String PREFIX = "CRU1:";
	private static final int MAX_DECODED_BYTES = 1 << 20;

	private String clan;
	private String rankRules;
	private List<String> ignoredRanks = new ArrayList<>();
	private List<String> ignoredMembers = new ArrayList<>();
	/** member name -> YYYY-MM-DD */
	private Map<String, String> joinDates = new LinkedHashMap<>();

	public String encode(Gson gson)
	{
		byte[] json = gson.toJson(this).getBytes(StandardCharsets.UTF_8);
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		try (GZIPOutputStream gz = new GZIPOutputStream(bos))
		{
			gz.write(json);
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e);
		}
		return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bos.toByteArray());
	}

	/**
	 * @throws IllegalArgumentException if the text is not a valid share code
	 */
	public static SharedSettings decode(Gson gson, String text)
	{
		if (text == null)
		{
			throw new IllegalArgumentException("Clipboard is empty");
		}
		String code = text.replaceAll("\\s+", "");
		int idx = code.indexOf(PREFIX);
		if (idx < 0)
		{
			throw new IllegalArgumentException("Not a Clan Rank Ledger share code");
		}
		code = code.substring(idx + PREFIX.length());

		try
		{
			byte[] compressed = Base64.getUrlDecoder().decode(code);
			byte[] json = gunzip(compressed);
			SharedSettings s = gson.fromJson(new String(json, StandardCharsets.UTF_8), SharedSettings.class);
			if (s == null)
			{
				throw new IllegalArgumentException("Share code is empty");
			}
			if (s.ignoredRanks == null)
			{
				s.ignoredRanks = new ArrayList<>();
			}
			if (s.ignoredMembers == null)
			{
				s.ignoredMembers = new ArrayList<>();
			}
			if (s.joinDates == null)
			{
				s.joinDates = new LinkedHashMap<>();
			}
			return s;
		}
		catch (IllegalArgumentException | IOException | JsonParseException e)
		{
			throw new IllegalArgumentException("Share code is damaged or incomplete", e);
		}
	}

	private static byte[] gunzip(byte[] data) throws IOException
	{
		try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(data)))
		{
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[4096];
			int n;
			while ((n = in.read(buf)) > 0)
			{
				out.write(buf, 0, n);
				if (out.size() > MAX_DECODED_BYTES)
				{
					throw new IOException("Share code too large");
				}
			}
			return out.toByteArray();
		}
	}
}
