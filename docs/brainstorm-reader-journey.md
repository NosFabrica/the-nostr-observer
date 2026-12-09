# The Observer in Brainstorm: questions from a reader's journey

*Questions for review, 7 December 2026. Updated 9 December with one request, a name of the
reader's own (1d), and with what Brainstorm has built since: its setup questions now save three
settings as plain tags (section 1). No code changes here. Where a question touches something
[`PLAN.md`](PLAN.md) lists as settled, it says so.*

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

| Step | What the reader does | In Brainstorm today | Still needs |
|---|---|---|---|
| 1 | Answers three questions: where they are, their teams, what they love reading about. A small sketch of a front page fills in as they answer. | Built. `place` is the existing param; teams and topics are saved as plain tags. | A printer that reads teams and topics (section 1) |
| 2 | Chooses who prints, and when: their Assistant every morning, or their own AI app (Claude, or another that supports MCP), which needs no AI key. | Built with today's printers: the Assistant, the reader's devices, or only when they press Print. | Their own AI app (section 3) |
| 3 | May give the paper a name of their own. It is the last question and optional: left empty, the paper keeps the default. | Built. The name is saved as a plain tag. | A printer that reads the name (1d) |
| 4 | The paper arrives each morning under that name, with their weather, fixtures and a band per topic. | Not built: the paper prints as it does today. | The settings above, and the page and its checks (section 2) |
| 5 | Reads it in Brainstorm: days across the top, every setting in one panel. | Built. The paper stays light inside the app's dark. | Nothing new, unless 2d is accepted |

**As built** (Brainstorm-UI, 9 December; example answers):

| | |
|---|---|
| <img src="brainstorm-reader-journey/built-1-questions.jpg" width="440" alt="Step 1 as built: the third question, with a place, two teams and three topics answered"> | <img src="brainstorm-reader-journey/built-2-who-prints.jpg" width="440" alt="Step 2 as built: the Assistant, the reader's devices, or only when they ask, with the notice that the Assistant's Observer is public"> |
| <img src="brainstorm-reader-journey/built-3-name.jpg" width="440" alt="Step 3 as built: What is your paper called?"> | |

Each of these questions tells the reader that no printer uses the answer yet, and the sketch
beside them says it is only a sketch.

**Proposed** (the earlier throwaway prototype):

| | |
|---|---|
| <img src="brainstorm-reader-journey/proposed-who-prints.jpg" width="440" alt="Proposed: the reader's own AI app as a printer"> | <img src="brainstorm-reader-journey/proposed-reader.jpg" width="440" alt="Proposed: the paper in Brainstorm under the reader's name, light"> |
| <img src="brainstorm-reader-journey/proposed-reader-dark.jpg" width="440" alt="Proposed: the same paper, dark"> | |

The paper in the proposed stills is the fork's saved sample from September, not a page the engine
printed, shown under a name an example reader typed. "News and Other Stuff" in the first of them
is the fork's default and only an example: Brainstorm's built screens keep this repo's default,
"The Nostr Observer".

## 1. New settings on the schedule

**What Brainstorm writes as of 9 December.** This is merged to Brainstorm's staging branch
([Brainstorm-UI#439](https://github.com/NosFabrica/Brainstorm-UI/pull/439)) and is not yet in
production.

| Tag | Shape | Limits | Meant for | Read today by |
|---|---|---|---|---|
| `teams` | `["teams", "<name>", …]` | up to 5, each one line cut at 40 characters | the writer: a fixtures and results box | no printer |
| `topics` | `["topics", "<phrase>", …]` | up to 5, each one line cut at 40 characters | the writer: a "Your topics" band | no printer |
| `masthead` | `["masthead", "<name>"]` | one line, cut at 60 characters | the writer: the paper's name (1d) | no printer |

- All three are on the private side, absent by default, and removed when the reader empties them.
  Text is cleaned as `clean()` cleans it here.
- They are plain tags, not `param`s, for the reason in 1b.
- `place` is written as the existing param (1c). Nothing else new is written.
- Still only proposed, and not written: `pages-off`, the names of desks or standing sections to
  leave out (for example `Sudoku`), with everything in unless named.

What we checked before writing them, as far as we can see:

- `unknownParams` (Quartz at this repo's pin, `8c21607`) looks only at `param` tags, so
  `FrontPageParams.understands` and the service's `UNKNOWN_PARAMS` outcome are not affected.
- The service reads the schedule and never signs one, and it reads settings by param name, so it
  neither loses these tags nor acts on them.
- Quartz's and Amethyst's edits of a schedule keep the private tags they do not know.
- Saving them makes a new version of the schedule, as any edit does, so a run that is under way
  when the reader saves ends as `SCHEDULE_CHANGED`.

The questions:

- **1a.** Are these names and shapes acceptable? If you would rather have others, changing them
  is a small change on Brainstorm's side while this is only on staging.
- **1b.** Tags, not params. As `param`s these would stop every printer that has not learned them.
  Amethyst's settings plan
  (`commons/plans/2026-11-20-observer-synced-settings-and-editions.md`) gives the other route for
  the `edition` records: "a new tag, not a param: it says nothing about how the task runs, so a
  printer that doesn't know it keeps it and still runs." A paper printed without a reader's topics
  is still a correct paper. *This sits beside a settled line:* `PLAN.md` says the schedule's
  options are `param` tags. Is the tag route acceptable for these three, or should they become
  params once the printers know them?
- **1c.** `place`. Brainstorm now uses the same lookup and writes the same value as Amethyst (a
  name, latitude and longitude to 0.01°, `us` or `metric`), and tells the reader that papers
  printed by Brainstorm carry no weather yet. This repo lists `place` as understood and does not
  read it. Amethyst's later plan makes the weather a desk handed to the writer, for papers that
  stay private only. Is the same desk planned for the engine here, and does "private only" hold
  for a paper the Assistant prints?
- **1d.** A name of the reader's own. *A request, from the Brainstorm team's review of the
  journey: a reader can name their paper if they want to, and gets the default if they do not.*
  The paper already has a masthead: the writer is given it, keeps it, and may change it by
  announcing one (`<!-- masthead: … -->`), which the next edition inherits. What was missing is a
  way for the reader to say it. Brainstorm now saves the reader's choice as the `masthead` tag
  above, cut at 60 characters as `announcedIn` already cuts an announced one. What is asked of the
  printers:
  - **Set:** the brief gives it as the reader's choice. The writer prints it, does not announce
    another, and the page carries it from the next edition on.
  - **Absent:** exactly as today. The standing name, "The Nostr Observer" by default, and a writer
    free to rename it when the day warrants.
  - One thing we noticed while reading: `JsoupPaperBoundary.headline` and `latestSection` leave
    out a heading only when it equals the house `MASTHEAD`, so, as far as we can see, a paper
    under any other name can have that name read as its lead headline.

  The motto could take the same route; the journey does not ask the reader for one. *The product
  stays The Observer, as settled; this is only the title on one reader's own paper, as "The Nostr
  Observer" is the house one.*

## 2. What the page and its checks allow

The proposed reader still is the page we would like to reach. Checked against
`JsoupPaperBoundary` and `PAPER_CSP` as of `c06aab0`:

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
  newsprint? If not, Brainstorm keeps the paper light and frames it, as it does today.

## 3. A reader's own AI app as a printer

The `nostr-observer` skill here already prints with Claude Code as the writer, for someone with a
checkout. The journey's second printer is the same idea for a reader without one, in whichever app
they use: they add Brainstorm's MCP once to Claude, or to another app that supports MCP, and each
morning that app reads the day's digest and the reader's settings, writes the page, and hands it
back to be checked and kept. The model work runs on that app's own plan, so this printer
needs no AI key. The other printers are unchanged: the paper is written with the reader's AI key
(NIP-FA), on whichever model the schedule names, or by the service's fallback writer for a reader
with no model yet.

Brainstorm has not built this printer and does not offer it: its "Who prints" question lists only
the printers that exist.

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

## Where Brainstorm stands

As of 9 December, on Brainstorm's staging branch:

- **Step 5 is built** with the params that exist: who prints, when, publishing, `place`
  ([Brainstorm-UI#431](https://github.com/NosFabrica/Brainstorm-UI/issues/431)).
- **Steps 1 to 3 are built** as six short questions for a reader with no schedule and no paper,
  asked once on a device and skippable. Every answer is written in one edit of the schedule. The same name,
  teams and topics can be changed later in the settings panel.
- **Naming the Assistant** from those questions happens only after the reader says yes to a public
  Observer, as it does elsewhere in Brainstorm.
- **Nothing here changes the page or what a printer does.** A reader's teams, topics and name are
  kept and wait for a printer to read them.

Still waiting on the answers above: printers reading the three tags (section 1), `pages-off`, the
page (section 2), and a reader's own AI app (section 3).
