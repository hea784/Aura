# Aura — Design Contract

## THESIS
A private browser's home is a **card catalog of the sites you keep**, not a feed of tiles. Refuses the
category default of "big hero title + stacked white cards on a candy gradient".

## OWN-WORLD
- **Ground**: deep midnight enamel blue (dark) / cool paper white (light). No multi-hue gradients.
- **Material rule (Apple HIG)**: glass belongs to the functional layer only — navigation bar,
  floating controls, panels. **Content never gets glass** ("Do not apply glass to content"): list
  containers are standard surfaces with a hairline edge. The old build glazed every card, which is
  what read as plastic.
- **Color roles (from the midnight-transit raise)**: green = protected, scarlet = blocked,
  amber = warning, cobalt = selection. One accent carries selection; the rest is neutral.
- **Type**: system sans, one family; counts in tabular figures; labels sentence case.
- **Component language**: rows, not cards. One glass-free container per group, hairline-separated
  rows inside it, one trailing affordance per row.
- **Icons**: Material Icons Outlined (a real library). The hand-drawn Bezier icon set is gone.

## STORY
The user sees their sites as an orderly catalog they own. Protection state is a quiet badge beside
the page name, not a banner. Adding a site is the one obvious action. Everything else is one tap
away in Settings.

## FIRST VIEWPORT (空间)
1. 44dp top bar: page name at 17sp (not a large title) + status badge on the right.
2. Add field as a full-width pill, directly under the bar — the primary action, no FAB competing.
3. One surface container holding all site rows, hairline-separated.
4. Bottom navigation bar, glass, three destinations.
No large title: the list and the add field own the first screen.

## FORM
Card catalog (grounded candidate 3 of 7), seed key `e4558d08`, raised by the midnight-transit
diagram's palette discipline and by minimalism-and-swiss-style's "essential elements only"
(ui-ux-pro-max style match).

## FINISH
unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict,
and DESIGN.md
