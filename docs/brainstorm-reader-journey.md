# The Observer in Brainstorm: questions from a reader's journey

*Questions for review, 7 December 2026. Updated 9 December with one request, a name of the
reader's own (1d), and with what Brainstorm has built since: its setup questions save three
settings as plain tags, Brainstorm's own print now reads them (section 1), and Brainstorm shows a
paper in a look of its own inside its own frame, with a section bar and a portrait beside a
quotation (section 2). Section 4, on printing now through the Assistant, was added the same day.
No code changes here. Where a question touches something [`PLAN.md`](PLAN.md) lists as settled,
it says so.*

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
| 1 | Answers three questions: where they are, their teams, what they love reading about. A small sketch of a front page fills in as they answer. | Built. `place` is the existing param; teams and topics are saved as plain tags, and a paper the reader prints in Brainstorm uses them. | The other printers reading teams and topics (section 1) |
| 2 | Chooses who prints, and when: their Assistant every morning, or their own AI app (Claude, or another that supports MCP), which needs no AI key. | Built with today's printers: the Assistant, the reader's devices, or only when they press Print. | Their own AI app (section 3) |
| 3 | May give the paper a name of their own. It is the last question and optional: left empty, the paper keeps the default. | Built. The name is saved as a plain tag, and a paper the reader prints in Brainstorm carries it. | The other printers reading the name (1d) |
| 4 | The paper arrives each morning under that name, with their weather, fixtures and a band per topic. | Partly. A paper the reader prints in Brainstorm carries the name, a "Your topics" band and a "Your teams" box. The morning paper prints as before, and no paper has weather or fixtures. | The settings above in the morning printers, and the page and its checks (section 2) |
| 5 | Reads it in Brainstorm: days across the top, every setting in one panel. | Built. Brainstorm shows its own copy of the paper in its own type and colours, light or dark with the app, with its sections in a row under the nameplate and a portrait beside a quotation. The edition is unchanged. | Nothing new. Section 2 asks whether any of that look should be shared |

**As built** (Brainstorm-UI, 9 December; example answers):

| | |
|---|---|
| <img src="brainstorm-reader-journey/built-1-questions.jpg" width="440" alt="Step 1 as built: the third question, with a place, two teams and three topics answered"> | <img src="brainstorm-reader-journey/built-2-who-prints.jpg" width="440" alt="Step 2 as built: the Assistant, the reader's devices, or only when they ask, with the notice that the Assistant's Observer is public"> |
| <img src="brainstorm-reader-journey/built-3-name.jpg" width="440" alt="Step 3 as built: What is your paper called?"> | |

Each of these questions tells the reader that papers printed in Brainstorm use the answer, that
their Assistant and Amethyst do not yet, and that a published paper shows it. The sketch beside
them says the same.

**Printed in Brainstorm** (9 December, with the example name above; not saved or published):

<img src="brainstorm-reader-journey/printed-masthead.jpg" width="880" alt="The top of a paper printed in Brainstorm under a reader's own name, The Lisbon Morning">

**As shown in Brainstorm** (9 December; the same edition as above, light and dark, in the app's
own frame only):

| | |
|---|---|
| <img src="brainstorm-reader-journey/shown-light.jpg" width="440" alt="The same edition as Brainstorm shows it: a heavy serif nameplate set flush left, mono labels, and a row of the paper's sections under the dateline, light"> | <img src="brainstorm-reader-journey/shown-dark.jpg" width="440" alt="The same edition as Brainstorm shows it in its dark theme, with the same row of sections"> |

The still above these two is that edition in the house look, which is how a paper is saved and
published. Brainstorm does not change it. The portraits are not in these stills, because they
would show real people's names and pictures.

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
| `teams` | `["teams", "<name>", …]` | up to 5, each one line cut at 40 characters | the writer: a "Your teams" box (1e) | Brainstorm's own print |
| `topics` | `["topics", "<phrase>", …]` | up to 5, each one line cut at 40 characters | the writer: a "Your topics" band | Brainstorm's own print |
| `masthead` | `["masthead", "<name>"]` | one line, cut at 60 characters | the writer: the paper's name (1d) | Brainstorm's own print |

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

**What reads them today.** One printer: Brainstorm's own print, which runs in the reader's
browser with their AI key when they press Print
([Brainstorm-UI#442](https://github.com/NosFabrica/Brainstorm-UI/pull/442), on staging, not yet
in production). The service here and Amethyst are unchanged and do not read the tags.

- **Where it reads them.** From the schedule the reader has unlocked in that session. With the
  schedule locked, or none of the three set, the print is exactly as before: the same requests to
  the relay and the same message to the writer.
- **The brief is not edited.** Brainstorm keeps its copy of the brief identical to Amethyst's, and
  a test pins it. Everything below is in the edition's header, above the corpus, and in the corpus.
- **`masthead`.** The header's `Masthead:` line carries the reader's name in place of the standing
  one, with one more line: the reader named this paper, print that name, and do not announce
  another. Absent, it is as today.
- **`topics` and `teams`.** Each is one more ranked search through the reader's own lens over the
  same 24 hours, with its words added. A post is kept only when the words are one of its hashtags,
  in an article's title or summary, or in its opening lines. Copies are dropped, and at most eight
  posts are kept for each. They join the corpus under a heading of their own, so the page check
  accepts a quote from them as it does from any other post.
- **What the writer is asked.** A band headed "Your topics" and a box headed "Your teams", with an
  item for each one that has posts. The ones with none are named and left out. The search matches
  words and not meanings, so the writer is also told to leave out a post that only shares the name.
- **No fixtures.** Brainstorm has no sports data. A team is read as a topic is: what the reader's
  network posted about it. The writer is told never to give a fixture, a score, a result or a date
  that is not in a post.
- **A search the relay did not answer** is counted with the desks that did not answer. It is never
  written up as a quiet day, and it never stops a print.

One print has been run this way, with example settings (a name, four topics, three teams), and
was not saved or published. It printed in one round with 72 quotes checked. The name was the
masthead, and the band and the box ran. A team with no posts was left out, and so was a team whose
only post used the same word for something else. One print with one model shows the route can
work; it does not show how reliably it does.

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
  - **In Brainstorm's own print** both already hold (above), from the header and not the brief.
  - One thing we noticed while reading: `JsoupPaperBoundary.headline` and `latestSection` leave
    out a heading only when it equals the house `MASTHEAD`, so, as far as we can see, a paper
    under any other name can have that name read as its lead headline. Brainstorm's print progress
    had the same gap and now leaves out the reader's name as well as the house one.

  The motto could take the same route; the journey does not ask the reader for one. *The product
  stays The Observer, as settled; this is only the title on one reader's own paper, as "The Nostr
  Observer" is the house one.*

- **1e.** Teams without fixtures. The fork's September sketch filled a fixtures box from an
  outside sports service, which would send a reader's teams to a third party. Brainstorm reads a
  team only from the reader's network. Should the other printers give `teams` the same meaning, or
  is a sports source wanted here?
- **1f.** Where the wording lives. Brainstorm put its instructions in the edition's header so the
  shared brief stays the same in every printer. If the printers here come to read the tags, should
  that wording move into the brief, so every printer asks the writer for the same band and box?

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

**What Brainstorm does in its own frame, as of 9 December**
([Brainstorm-UI#443](https://github.com/NosFabrica/Brainstorm-UI/pull/443) and
[Brainstorm-UI#444](https://github.com/NosFabrica/Brainstorm-UI/pull/444), merged to its staging
branch, not yet in production). Nothing in the table changes: all of it is done to the copy
Brainstorm's frame shows, after the page has passed its checks, and none of it is in the edition.

- **The edition is untouched.** What is validated, saved, downloaded and published is the page
  as before, light, in the house look. The brief and the house stylesheet the writer is shown are
  not edited. A shown copy that loses Brainstorm's block is that edition again.
- **A second stylesheet, set after the house one.** It changes type, the nameplate, colours and
  the boxes, and leaves layout to the house stylesheet. The app writes it, never the writer.
- **Fonts are carried inside that copy** as `data:` files, so nothing is fetched and no server
  learns who is reading. The frame's policy is `PAPER_CSP` plus `font-src data:` and admits no
  address. The page check is unchanged and still refuses `@font-face` in what the writer sends.
- **Dark is a second set of tokens** keyed on an attribute on the root, which the app sets from
  its own theme. `prefers-color-scheme` is not used, for the reason the house stylesheet gives.
- **A section bar, set into the markup.** The app reads the page's own parts (the first
  `.fold`, each `.box-head`, each `.band-head`, and the `.kicker` that opens a cell of a band
  with no heading) and sets a `<nav>` of links under the nameplate, with an `id` on each part.
  One thing we measured that bears on the table's "allowed" row: a frame filled through
  `srcdoc` resolves a plain `#id` against the address of the app around it, so in Chromium the
  link loaded the app into the frame. Brainstorm's links are `about:srcdoc#id`, which reach the
  section in Chromium and in Safari (an iPhone simulator). A paper that carried its own `#`
  links would need the same rewrite in any app that shows it through `srcdoc`.
- **Author pictures, set into the markup.** A small portrait in the paragraph that quotes a
  person, their name beneath: one to a story, one per person on the page, each a link to the
  person. A citation names the note and not its author, so the app asks its relays for the cited
  notes and then for their authors' profiles. It tries each picture itself first and gives the
  frame only ones that load, since a frame with no script cannot take a broken one away.
  Pictures are `https` only, asked for with no referrer, and go through Brainstorm's image proxy
  where there is one. `img-src https:` already admits them, so the frame's policy is unchanged.
- **Still no script.** The frame stays a sandbox without scripts, so the "3h ago" times, the
  "no new posts since" line and the switch are not there.

That answers 2a, 2b and 2d for Brainstorm's own copy. What is left of each is whether the paper
itself should change.

- **2a.** Fonts. Brainstorm now supplies them for its own copy only, and published copies keep
  the house stack. Is that the intended split, or is there an acceptable way for the page itself
  to carry a fixed set of faces, so a paper is set in the same type wherever it is read?
- **2b.** Author pictures. Brainstorm now adds them to its own copy only. Could profile pictures
  of quoted authors join the art shortlist, so the paper itself carries them, or are they left
  out on purpose? If on purpose, say if an app adding them to its own copy is a problem. And a
  smaller one: the lookup above exists because a citation carries the note's id alone. Would a
  citation that also named the author (an `nevent` can) be acceptable in the shared link form?
- **2c.** Script. We assume no: the three behaviours above would live in the app around the frame,
  or be dropped. Say if that assumption is wrong.
- **2d.** Light and dark. *This touches a settled point.* The house stylesheet's comment gives the
  reason the dark blocks were removed: inside the reader's frame, `prefers-color-scheme` would
  follow the OS rather than the app. Brainstorm has its own light and dark, and a light page inside
  a dark app was the one place the journey looked unfinished. Brainstorm now darkens its own copy
  as described above, and the paper itself stays light: the edition carries no dark tokens and no
  theme attribute. We read "always light" as settled for the paper and not for an app's own copy
  of it; say if it was meant to bind both. If it was not, should the dark tokens live in the house
  stylesheet, keyed on a root attribute only the showing app sets, so every app darkens a paper
  the same way? Or should they stay each app's own?
- **2e.** One look or several. The same edition now looks different in Brainstorm than on the
  reader's Observer site and in Amethyst. Is a look of an app's own acceptable to the team, or
  should a paper look the same wherever it is read?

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

## 4. Printing now, with the app closed

A reader can print a paper themselves in Brainstorm, in the page, with their own AI key. On a
phone that print only moves while the app is on screen: the phone suspends an app seconds after it
is left, and the model's answer stops arriving. Brainstorm now picks such a print up when the
reader comes back
([Brainstorm-UI#448](https://github.com/NosFabrica/Brainstorm-UI/pull/448)), but it cannot finish
one with the app closed. The Assistant can: it already prints the morning paper that way.

So the question is whether a reader could ask their Assistant to print now. As far as we could
read here and in assistant-runner, nothing lets them: the service prints only when the schedule
says an occurrence is due, and a wake for one that isn't ends `NOT_DUE`. Brainstorm has built
nothing for this and will not work around it without an answer.

- **4a.** Is assistant-runner running and waking this service today, on staging or in production,
  and with what `POLL_SECONDS`? Brainstorm already offers "My Brainstorm Assistant" as a printer,
  and should only do so where a paper will come of it.
- **4b.** Would you accept a print asked for by the owner, and in which shape: (i) the client
  moving `cron` to the next minute and putting it back afterwards; (ii) a wake by hand behind an
  authenticated endpoint, as a `v2` of the wake's contract; (iii) something in the event itself,
  such as a run-requested tag or a run-once form? *(iii) touches a settled point: the schedule's
  shape.*
- **4c.** A print asked for on a day that already has an edition ends `ALREADY_PRINTED`. Should
  one asked for by hand be exempt? If so, does it replace the day's edition on the Assistant's
  site, and how would it be keyed in `observer.runs`?
- **4d.** Can the service tell the owner what became of a run: accepted, started, ended, and the
  outcome? Today outcomes are in the logs and in `observer.runs`, and the only thing a client can
  see is a new edition on the site. An authenticated read, or a small event signed by the
  Assistant, would either serve.
- **4e.** Does the index relay hold kind 34817? If it does not, how soon is a changed schedule
  seen, and what is the expected time from a change to a wake?
- **4f.** If a client changes the schedule again once a print has claimed its occurrence, does
  that print still finish and publish? From the README the schedule is read once more right before
  the claim (`SCHEDULE_CHANGED`) and not after; please confirm.
- **4g.** A paper printed this way would leave out the reader's name, topics and teams until the
  service reads the three tags: that is section 1's question, repeated here only because it
  decides whether an on-demand paper matches the one a reader prints in the page.
- **4h.** For a reader on the fallback writer, would a print asked for by hand count against the
  one edition in 20 hours? Should it be refused for them?
- **4i.** What limit should guard prints asked for by hand? Each new occurrence is a new row and
  may spend the reader's money, and a run that reached the model is never run again.
- **4j.** How long do prints take in practice with readers' own keys, and is the 438 s cut-off
  staying? Brainstorm would need to tell a reader how long to expect.
- **4k.** An Observer site with one `p` and no `client` tag appeared on the production relay on
  9 December. If the service did not publish it, do you know what did?

## Where Brainstorm stands

As of 9 December, on Brainstorm's staging branch:

- **Step 5 is built** with the params that exist: who prints, when, publishing, `place`
  ([Brainstorm-UI#431](https://github.com/NosFabrica/Brainstorm-UI/issues/431)).
- **Steps 1 to 3 are built** as six short questions for a reader with no schedule and no paper,
  asked once on a device and skippable. Every answer is written in one edit of the schedule. The
  same name, teams and topics can be changed later in the settings panel.
- **Naming the Assistant** from those questions happens only after the reader says yes to a public
  Observer, as it does elsewhere in Brainstorm.
- **A paper printed in Brainstorm reads the three tags**
  ([Brainstorm-UI#442](https://github.com/NosFabrica/Brainstorm-UI/pull/442)): the name as the
  masthead, and topics and teams as searches through the reader's own lens.
- **The morning paper is unchanged.** Printed by the Assistant or by the reader's devices, it does
  not read the tags, and Brainstorm tells the reader so.
- **A print the phone cuts off is picked up**
  ([Brainstorm-UI#448](https://github.com/NosFabrica/Brainstorm-UI/pull/448)) when the reader is
  back, from what it had read and planned. It still needs the app on screen (section 4).
- **Brainstorm shows a paper in a look of its own**
  ([Brainstorm-UI#443](https://github.com/NosFabrica/Brainstorm-UI/pull/443),
  [Brainstorm-UI#444](https://github.com/NosFabrica/Brainstorm-UI/pull/444)): its own type and
  colours, light or dark with the app, its sections in a row under the nameplate and a portrait
  beside a quotation, on the copy in its frame only. The edition is unchanged.

Still waiting on the answers above: the other printers reading the three tags (section 1),
`pages-off`, whether the paper itself should change (section 2), a reader's own AI app
(section 3), and printing now through the Assistant (section 4).
