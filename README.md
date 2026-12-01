# Clan Rank Ledger

A RuneLite plugin for clan staff that shows which members are due a rank up based on how long they have been in the clan.

## Features

- Reads every clan member, their rank and their **join date** straight from the game (no third-party server).
- **Rank rules**: `days=Rank` per line, for example:
  ```
  3=Corporal
  7=Sergeant
  14=Lieutenant
  30=Captain
  60=General
  120=Officer
  180=Commander
  270=Colonel
  365=Brigadier
  540=Admiral
  ```
- **Member list highlight**: members who need a rank up are coloured in the in-game clan *Member list*, and their rank shows the target, e.g. `Captain -> General`.
- **Higher than expected**: members whose rank from your rules is above what their time in the clan gives (e.g. a General after 20 days) are shown in their own colour. Special ranks like Administrator or Maxed are never flagged. Can be turned off.
- **Showing: All / Rank-ups** button at the top of the Member list: Rank-ups shows only members due a rank up or ranked higher than expected.
- When you open a member's **Set rank** dropdown, the rank they should get is highlighted.
- **Side panel** with search and an *Only members needing a rank up* filter. Right-click a member to:
  - ignore / un-ignore them
  - ignore everyone with their rank (e.g. Wrath, Justiciar)
  - set a custom join date (`DD-MM-YYYY`), or go back to the in-game date
- **Ignored ranks**: rank titles that are never suggested for a rank up.
- **Share settings**: copies one code containing your rules, ignored ranks, ignored members and custom join dates. Staff paste it with **Import** and choose *Merge* or *Replace*.
- **Login check**: after logging in, a chat message says how many members need a rank up (or that none do). Can be turned off in the settings.
- **Copy rank-up list**: copies everyone due a rank up as text, ready to post in Discord.

## How rank ups are decided

A member needs a rank up when the highest rule they have reached (by days since joining) points at a rank above their current one. Ranks are compared using the clan's own rank order, so members already at or above the target (Maxed, Elite and so on) are left alone unless they rank below it.
