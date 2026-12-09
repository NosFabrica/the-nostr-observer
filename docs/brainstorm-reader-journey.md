# The Observer in Brainstorm: questions from a reader's journey

*Questions for review, 7 December 2026; updated 9 December with one request, a name of the
reader's own (1d). No code changes. Where a question touches something [`PLAN.md`](PLAN.md) lists
as settled, it says so.*

## Why this note

In September a fork of this repo explored a short setup (where you are, your teams, what you love
reading about), a livelier page, and a reader's own Claude as the printer. Since then the Observer
became a scheduled task printed by the reader's devices or their Brainstorm Assistant, and
Brainstorm gained an MCP of its own. This note re-asks those ideas against what exists today. It
replaces the fork's two earlier drafts (embedding hooks, no longer needed, and a stand-alone
connector handoff); neither was sent.

The design and the reader's experience are Brainstorm's to settle and are shown only as context.
**The questions are technical: what each step needs that does not exist yet.**

## The journey

| Step | What the reader does | Needs |
|---|---|---|
| 1 | Answers three questions: where they are, their teams, what they love reading about. A small front page fills in as they answer. | New settings (section 1) |
| 2 | Chooses who prints: their Assistant every morning, or their own AI app (Claude, or another that supports MCP), which needs no AI key. | MCP tools (section 3) |
| 3 | May give the paper a name of their own. It is the last question and optional: left empty, the paper keeps the default. | A reader-set name (1d) |
| 4 | The paper arrives each morning under that name, with their weather, fixtures and a band per topic. | The page and its checks (section 2) |
| 5 | Reads it in Brainstorm, in the app's own light or dark: days across the top, every setting in one panel. | Nothing new: it uses today's params (the panel's Name field waits on 1d) |

| | |
|---|---|
| <img src="brainstorm-reader-journey/1-where.jpg" width="440" alt="Step 1: Where are you?"> | <img src="brainstorm-reader-journey/3-who-prints.jpg" width="440" alt="Step 2: Who prints it?"> |
| <img src="brainstorm-reader-journey/3b-name.jpg" width="440" alt="Step 3: What is your paper called?"> | <img src="brainstorm-reader-journey/4-reader.jpg" width="440" alt="Steps 4 and 5: the paper in Brainstorm under the reader's name, light"> |
| <img src="brainstorm-reader-journey/4-reader-dark.jpg" width="440" alt="Step 5: the same paper, dark"> | |

The stills are from a throwaway prototype in Brainstorm-UI. The paper in the frame is the fork's
saved sample from September, not a page the engine printed; from step 3 on it is shown under the
name the example reader typed.

## 1. New settings on the schedule

Proposed settings, all on the private side, all optional, each absent by default:

| Name | Values | Example | Used by |
|---|---|---|---|
| `teams` | up to 5 names | `Chicago Bulls`, `Chicago Cubs` | the writer: a fixtures and results box |
| `topics` | up to 5 short phrases | `Music`, `Bitcoin`, `Space` | the writer: a "Your topics" band |
| `pages-off` | names of desks or standing sections to leave out | `Sudoku` | the writer: everything is in unless named |

- **1a.** Are these names and shapes acceptable?
- **1b.** As `param`s they would stop every printer that has not learned them (`unknownParams`,
  the service's `UNKNOWN_PARAMS` outcome). Amethyst's settings plan
  (`commons/plans/2026-11-20-observer-synced-settings-and-editions.md`) gives another route for the
  `edition` records: "a new tag, not a param: it says nothing about how the task runs, so a printer
  that doesn't know it keeps it and still runs." A paper printed without a reader's topics is still
  a correct paper. May these three ride as such tags, so older printers keep printing?
- **1c.** `place`. Brainstorm will use the same lookup and write the same value as Amethyst (a
  name, latitude and longitude to 0.01°, `us` or `metric`). This repo lists `place` as understood
  and does not read it. Amethyst's later plan makes the weather a desk handed to the writer, for
  papers that stay private only. Is the same desk planned for the engine here, and does "private
  only" hold for a paper the Assistant prints?
- **1d.** A name of the reader's own. *A request, from the Brainstorm team's review of the
  journey: a reader can name their paper if they want to, and gets the default if they do not.*
  The paper already has a masthead: the writer is given it, keeps it, and may change it by
  announcing one (`<!-- masthead: … -->`), which the next edition inherits. What is missing is a
  way for the reader to say it. Proposed:
  - One more optional setting, `masthead`: one short line, cut at 60 characters as `announcedIn`
    already cuts an announced one.
  - **Set:** the brief gives it as the reader's choice. The writer prints it, does not announce
    another, and the page carries it from the next edition on.
  - **Absent:** exactly as today. The standing name, "The Nostr Observer" by default, and a writer
    free to rename it when the day warrants.
  - As in 1b, could it ride as a plain tag? A printer that has not learned it would print under
    the standing name instead of refusing the schedule.
  - One thing we noticed while reading: `JsoupPaperBoundary.headline` and `latestSection` leave
    out a heading only when it equals the house `MASTHEAD`, so, as far as we can see, a paper
    under any other name can have that name read as its lead headline.

  The stills' default, "News and Other Stuff", is the fork's and only an example: the default
  stays whatever this repo sets. The motto could take the same route; the journey does not ask the
  reader for one. *The product stays The Observer, as settled; this is only the title on one
  reader's own paper, as "The Nostr Observer" is the house one.*

## 2. What the page and its checks allow

The reader still is the page we would like to reach. Checked against `JsoupPaperBoundary` and
`PAPER_CSP` as of `c06aab0`:

| Part of the design | How it is made | Today |
|---|---|---|
| Masthead, motto | the writer, from the standing values | exists |
| Section bar linking to parts of the same page | `<a href="#…">` and `id` | allowed |
| Story photos | hotlinked `<img>` from the art shortlist | allowed |
| Author pictures beside a story | `<img>` of a profile picture | **refused**, as far as we can see: not on the shortlist |
| A display serif, a text serif, a mono for labels | font files | **refused**: `@font-face` and any CSS `url()`; the CSP loads nothing but art |
| "3h ago" times, a "no new posts since" line, a light and dark switch | one fixed script | **refused**: no `<script>`; `default-src 'none'` |
| Dark palette | a second set of tokens | **settled as always light** |

- **2a.** Fonts. Is there an acceptable way for the page to carry a fixed set of faces, or should
  the app showing the paper supply them for its own copy only, with published copies falling back
  to the house stack?
- **2b.** Author pictures. Could profile pictures of quoted authors join the art shortlist, or are
  they left out on purpose?
- **2c.** Script. We assume no: the three behaviours above would live in the app around the frame,
  or be dropped. Say if that assumption is wrong.
- **2d.** Light and dark. *This touches a settled point.* The house stylesheet's comment gives the
  reason the dark blocks were removed: inside the reader's frame, `prefers-color-scheme` would
  follow the OS rather than the app. Brainstorm has its own light and dark, and a light page inside
  a dark app is the one place the journey looks unfinished. Would a second set of tokens keyed on a
  class on the root element be acceptable, set only by the app showing the paper (`class` is
  already an allowed attribute), with published copies carrying no such class and staying
  newsprint? If not, Brainstorm keeps the paper light and frames it.

## 3. A reader's own AI app as a printer

The `nostr-observer` skill here already prints with Claude Code as the writer, for someone with a
checkout. The journey's second printer is the same idea for a reader without one, in whichever app
they use: they add Brainstorm's MCP once to Claude, or to another app that supports MCP, and each
morning that app reads the day's digest and the reader's settings, writes the page, and hands it
back to be checked and kept. The model work runs on that app's own plan, so this printer
needs no AI key. The other printers are unchanged: the paper is written with the reader's AI key
(NIP-FA), on whichever model the schedule names, or by the service's fallback writer for a reader
with no model yet.

It needs five tools: is the trust network ready, read the settings, change the settings, get the
day's digest, and hand in a page (which runs the same page checks and refuses what fails).

- **3a.** Brainstorm's MCP has eleven tools today, none about the paper. Its written rules exclude
  tools that start runs, sign or publish, and put posts in a separate Relay MCP. Given that, where
  would these five belong: the Relay MCP, a surface of their own beside this service, or nowhere?
- **3b.** The settings are encrypted between the reader and their Assistant. Should an
  app-written paper require the Assistant to be named on the schedule, so a server can read the
  settings and publish the accepted page as the Assistant does for its own?
- **3c.** Whose Observer site does an app-written paper appear on: the Assistant's, as above, or
  held for the reader to publish from their own app?

## For information

Step 5 will be built in Brainstorm first, with the params that exist (who prints, when,
publishing, `place`). Nothing in it writes a new param or changes the page. Steps 1 to 4, and the
panel's Name field, wait for the answers above.
