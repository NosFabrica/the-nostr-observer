// Query construction and the two rules a filter cannot express.
//
// The search string is the entire product: `observer:<pk> sort:rank` with a
// floor is the paper, and bare `sort:rank` is the control. Getting either
// wrong produces a page that looks completely normal and is not the product.

import { test } from 'node:test'
import assert from 'node:assert/strict'
import { DESKS, DEFAULT_TRUST_FLOOR, filterFor, belongs, parseImeta, shortlist } from '../scripts/corpus.mjs'

const OBSERVER = 'aa'.repeat(32)
const SOMEBODY = 'bb'.repeat(32)
const SINCE = 1_786_800_000
const UNTIL = 1_786_886_400

test('the observed query carries the observer, the sort and the floor', () => {
  const filter = filterFor([1], SINCE, UNTIL, 400, OBSERVER, 20)
  assert.equal(filter.search, `observer:${OBSERVER} sort:rank filter:rank:gte:20`)
})

test('the control run has NO observer and NO floor', () => {
  // Filtering the anonymous read would destroy the only comparison this
  // project makes. `include:spam` is the relay's auth-gate token, not a
  // filter: without it a bare `sort:rank` is CLOSED outright, and with it the
  // query is still the anonymous ranking (measured 2026-08-30).
  const filter = filterFor([1], SINCE, UNTIL, 400, null, 20)
  assert.equal(filter.search, 'include:spam sort:rank')
  assert.doesNotMatch(filter.search, /observer:|filter:rank/)
})

test('the window has BOTH ends', () => {
  // `until` was once carried all the way through and never put into a filter,
  // so a backdated run asked for "the 24 hours ending last Tuesday" and got
  // everything from last Monday to now instead.
  const filter = filterFor([1], SINCE, UNTIL, 400, OBSERVER, 20)
  assert.equal(filter.since, SINCE)
  assert.equal(filter.until, UNTIL)
})

test('the trust floor is 20, and it is not the same lever as limit', () => {
  assert.equal(DEFAULT_TRUST_FLOOR, 20)
  const tight = filterFor([1], SINCE, UNTIL, 10, OBSERVER, 50)
  assert.match(tight.search, /filter:rank:gte:50/)
  assert.equal(tight.limit, 10)
})

test('a live stream that has already ended is not a listing', () => {
  // Measured: of 18 in a 24-hour window, 11 were live and 7 had ended. A
  // filter cannot express "and the status tag says live".
  const live = DESKS.find((d) => d.key === 'live')
  const running = { id: '1', pubkey: SOMEBODY, tags: [['status', 'live']] }
  const finished = { id: '2', pubkey: SOMEBODY, tags: [['status', 'ended']] }
  assert.deepEqual(belongs(live, OBSERVER, [running, finished]).map((e) => e.id), ['1'])
})

test('the reader\'s own posts are not the news', () => {
  const notes = DESKS.find((d) => d.key === 'notes')
  const mine = { id: '1', pubkey: OBSERVER, tags: [] }
  const theirs = { id: '2', pubkey: SOMEBODY, tags: [] }
  assert.deepEqual(belongs(notes, OBSERVER, [mine, theirs]).map((e) => e.id), ['2'])
})

test('video asks for the deprecated kinds too, because that is where the video is', () => {
  // Measured on one 24-hour window at floor 20: kind 21 -> 0, kind 34235 -> 6;
  // kind 22 -> 0, kind 34236 -> 37. Asking only the current kinds prints none.
  assert.deepEqual(DESKS.find((d) => d.key === 'videos').kinds, [21, 34235])
  assert.deepEqual(DESKS.find((d) => d.key === 'shorts').kinds, [22, 34236])
  // Both halves of NIP-52: 31922 is all-day, 31923 is timed.
  assert.deepEqual(DESKS.find((d) => d.key === 'calendar').kinds, [31922, 31923])
})

test('no two desks share a kind, except Long-form and the Kitchen, which split it by tag', () => {
  // While the desks shared one REQ, two desks claiming the same kind collided
  // and the anonymous control run was filed as news. Each desk is its own REQ
  // now, so the one shared kind is safe only because the two `keeps` are
  // exact complements: a recipe goes to the Kitchen, everything else to
  // Long-form, nothing to both.
  const seen = new Map()
  const shared = new Set(['articles+kitchen'])
  for (const desk of DESKS) {
    for (const kind of desk.kinds) {
      if (seen.has(kind)) {
        assert.ok(shared.has(`${seen.get(kind)}+${desk.key}`), `kind ${kind} is on both ${seen.get(kind)} and ${desk.key}`)
        continue
      }
      seen.set(kind, desk.key)
    }
  }
  const articles = DESKS.find((d) => d.key === 'articles')
  const kitchen = DESKS.find((d) => d.key === 'kitchen')
  const recipe = { id: 'r', pubkey: SOMEBODY, kind: 30023, tags: [['t', 'zapcooking']] }
  const essay = { id: 'e', pubkey: SOMEBODY, kind: 30023, tags: [['t', 'bitcoin']] }
  assert.deepEqual(belongs(articles, OBSERVER, [recipe, essay]).map((e) => e.id), ['e'])
  assert.deepEqual(belongs(kitchen, OBSERVER, [recipe, essay]).map((e) => e.id), ['r'])
})

test('imeta is parsed as space-separated key/value inside each tag element', () => {
  const meta = parseImeta(['imeta', 'url https://ex.example/a.jpg', 'm image/jpeg', 'dim 1200x800', 'alt a cat'])
  assert.equal(meta.url, 'https://ex.example/a.jpg')
  assert.equal(meta.m, 'image/jpeg')
  assert.equal(meta.dim, '1200x800')
  assert.equal(meta.alt, 'a cat')
})

test('the shortlist filters on the declared MIME, not the URL suffix', () => {
  // imeta carries VIDEO as often as stills, and plenty of `.jpg` in a URL is a
  // redirect to something else.
  const events = {
    pictures: [
      { id: 'p1', kind: 20, pubkey: SOMEBODY, content: 'a still', tags: [['imeta', 'url https://ex.example/still.jpg', 'm image/jpeg', 'alt a still']] },
      { id: 'p2', kind: 20, pubkey: SOMEBODY, content: 'a clip', tags: [['imeta', 'url https://ex.example/clip.jpg', 'm video/mp4']] },
      { id: 'p3', kind: 20, pubkey: SOMEBODY, content: 'insecure', tags: [['imeta', 'url http://ex.example/plain.jpg', 'm image/jpeg']] },
    ],
  }
  const art = shortlist(events, {})
  assert.deepEqual(art.map((a) => a.url), ['https://ex.example/still.jpg'])
  assert.equal(art[0].id, 'art-1', 'ids are what the writer cites')
  assert.equal(art[0].alt, 'a still', 'alt is the difference between a caption and a gap')
})

test('the same URL is shortlisted once', () => {
  const tag = ['imeta', 'url https://ex.example/a.jpg', 'm image/jpeg']
  const art = shortlist({ pictures: [
    { id: 'p1', kind: 20, pubkey: SOMEBODY, content: '', tags: [tag] },
    { id: 'p2', kind: 20, pubkey: SOMEBODY, content: '', tags: [tag] },
  ] }, {})
  assert.equal(art.length, 1)
})

// --- the digest is the reader's context, and they pay for it every run -----

test('the digest is bounded, and says what it held back', async () => {
  const { fit, digest, DEFAULT_DIGEST_BUDGET } = await import('../scripts/corpus.mjs')
  const mk = (n, kind, len) => Array.from({ length: n }, (_, i) => ({
    id: String(i).padStart(64, '0'), pubkey: 'aa'.repeat(32), kind, created_at: 1_786_900_000, content: 'x'.repeat(len), tags: [],
  }))
  const desks = { notes: mk(600, 1, 400), articles: mk(100, 30023, 5000), calendar: mk(100, 31923, 300) }
  const { kept, trimmed } = fit(desks)

  assert.ok(Object.keys(trimmed).length > 0, 'a busy window should be trimmed')
  assert.ok(kept.notes.length >= 300, `notes must keep their floor, kept ${kept.notes.length}`)
  assert.ok(kept.articles.length < 100, 'long-form gives way once the notes are at their floor')

  const text = digest({ observerNpub: 'n', relay: 'r', floor: 20, since: 0, until: 1, code: 'A', desks, control: [], overlap: 0, profiles: {}, art: [] })
  // NO SILENT CAPS: a digest that quietly drops half the long-form reads as a
  // quiet day for long-form, and a thin honest paper is supposed to mean one.
  for (const key of Object.keys(trimmed)) {
    assert.match(text, new RegExp(`${key}: showing \\d+ of \\d+`), `${key} was trimmed without saying so`)
  }
  assert.ok(text.length < DEFAULT_DIGEST_BUDGET * 1.1, `digest was ${text.length} characters`)
})

test('a quiet day is never trimmed', async () => {
  const { fit } = await import('../scripts/corpus.mjs')
  const quiet = { notes: Array.from({ length: 30 }, (_, i) => ({ id: String(i).padStart(64, '0'), pubkey: 'a', content: 'short', tags: [] })) }
  assert.deepEqual(fit(quiet).trimmed, {})
})

// --- which notes the writer reads --------------------------------------------

const hex = (n) => n.toString(16).padStart(64, '0')
const long = 'A post with something in it, said at enough length that it would stand up in a newspaper column by itself.'

test('short replies are dropped, short posts of their own are kept', async () => {
  const { selectNotes } = await import('../scripts/corpus.mjs')
  const note = (n, content, tags = []) => ({ id: hex(n), pubkey: hex(1000 + n), kind: 1, created_at: 1, content, tags })
  const { kept, picked } = selectNotes([
    note(1, 'GM'),
    note(2, 'Haha 💯', [['e', hex(90), '', 'root']]),
    note(3, `nostr:nevent1${'q'.repeat(120)} https://img.example/${'x'.repeat(120)}.jpg`, [['e', hex(90)]]),
    note(4, long, [['e', hex(90), '', 'reply']]),
    note(5, 'This one.', [['q', hex(91)], ['e', hex(91)]]),
    note(6, 'See this', [['e', hex(92), '', 'mention']]),
    note(7, '中継サーバーが止まった理由は電源ではなく設定の誤りだったと運営者が説明しています', [['e', hex(90)]]),
  ])
  assert.deepEqual(kept.map((e) => e.id), [1, 4, 5, 6, 7].map(hex))
  assert.deepEqual(picked, { read: 7, shortReplies: 2, noResponse: 0, overLimit: 0 })
})

test('one person has at most their five best-ranked notes', async () => {
  const { selectNotes, NOTES_PER_AUTHOR } = await import('../scripts/corpus.mjs')
  const ranked = Array.from({ length: 8 }, (_, i) => ({ id: hex(i + 1), pubkey: SOMEBODY, kind: 1, created_at: i, content: long, tags: [] }))
  const { kept, picked } = selectNotes(ranked)
  assert.deepEqual(kept, ranked.slice(0, NOTES_PER_AUTHOR))
  assert.equal(picked.overLimit, 3)
})

test('a response is counted by who it is from, once each, and never the author', async () => {
  const { countResponses } = await import('../scripts/corpus.mjs')
  const post = { id: hex(1), pubkey: SOMEBODY, kind: 1, created_at: 1, content: long, tags: [] }
  const article = { id: hex(2), pubkey: SOMEBODY, kind: 30023, created_at: 1, content: long, tags: [['d', 'a']] }
  const quiet = { id: hex(3), pubkey: SOMEBODY, kind: 1, created_at: 1, content: long, tags: [] }
  const said = (n, kind, who, tags) => ({ id: hex(100 + n), pubkey: who, kind, created_at: 2, content: '', tags })
  const counts = countResponses([post, article, quiet], [
    said(1, 7, hex(11), [['e', post.id]]),
    said(2, 1, hex(11), [['e', post.id, '', 'root']]),
    said(3, 6, hex(12), [['e', post.id]]),
    said(4, 1, hex(13), [['q', post.id]]),
    said(5, 9735, hex(99), [['e', post.id], ['P', hex(14)]]),
    said(6, 9735, hex(99), [['e', post.id], ['description', JSON.stringify({ pubkey: hex(15) })]]),
    said(7, 7, SOMEBODY, [['e', post.id], ['e', quiet.id]]),
    said(8, 1111, hex(11), [['a', `30023:${SOMEBODY}:a`]]),
  ])
  assert.deepEqual(counts, {
    [post.id]: { people: 5, replied: 1, shared: 2, reacted: 1, zapped: 2 },
    [article.id]: { people: 1, replied: 1, shared: 0, reacted: 0, zapped: 0 },
  })
})

test('a note nobody responded to is dropped, and the most discussed come first', async () => {
  const { selectNotes } = await import('../scripts/corpus.mjs')
  const ranked = [1, 2, 3, 4].map((n) => ({ id: hex(n), pubkey: hex(50 + n), kind: 1, created_at: 1, content: long, tags: [] }))
  const { kept, picked } = selectNotes(ranked, { [hex(2)]: { people: 1 }, [hex(3)]: { people: 9 }, [hex(4)]: { people: 1 } })
  assert.deepEqual(kept.map((e) => e.id), [3, 2, 4].map(hex))
  assert.equal(picked.noResponse, 1)
})

test('the best straight answers are printed under their post, and can be cited', async () => {
  const { pickAnswers, digest } = await import('../scripts/corpus.mjs')
  const post = { id: hex(1), pubkey: SOMEBODY, kind: 1, created_at: 1, content: long, tags: [] }
  const said = (n, who, tags, content = long) => ({ id: hex(n), pubkey: who, kind: 1, created_at: 2, content, tags })
  const to = [['e', post.id, '', 'root']]
  const deeper = [['e', post.id, '', 'root'], ['e', hex(10), '', 'reply']]
  const answers = pickAnswers([post], [
    said(9, hex(60), to, 'GM'), said(10, hex(61), to), said(11, hex(62), deeper), said(12, SOMEBODY, to),
    said(13, OBSERVER, to), said(14, hex(63), to), said(15, hex(64), to), said(16, hex(65), to),
  ], OBSERVER, new Set([hex(14)]))
  assert.deepEqual(answers.map((e) => e.id), [10, 15, 16].map(hex))
  const corpus = { observerNpub: 'npub1x', since: 0, until: 86_400, relay: 'wss://r', floor: 20, code: 'ABCDEF', control: [], overlap: 0, art: [], profiles: {}, desks: { notes: [post], answers }, responses: { [post.id]: { people: 2, replied: 2, shared: 0, reacted: 1, zapped: 0 } } }
  const text = digest(corpus)
  assert.match(text, /  response: 2 people \(2 replied, 1 reacted\)/)
  assert.ok(text.includes(`  answer [${hex(10)}] `))
  assert.ok(!digest({ ...corpus, desks: { notes: [], answers } }).includes('  answer ['), 'an answer goes with its post')
})

test('responses that cannot be read drop nothing', async () => {
  const { pull, digest } = await import('../scripts/corpus.mjs')
  const { closeAll } = await import('../scripts/nostr.mjs')
  const { fakeRelay, event } = await import('./fakerelay.mjs')
  const own = event(hex(2), { pubkey: hex(7), content: long })
  const relay = await fakeRelay((filters, sub) => {
    const f = filters[0]
    if (f['#e']) return [['CLOSED', sub, 'error: busy']]
    return [...(f.kinds.includes(1) && !f['#q'] ? [['EVENT', sub, own]] : []), ['EOSE', sub]]
  })
  try {
    const corpus = await pull({ relay: relay.url, observerHex: OBSERVER, until: 1_786_900_100 })
    assert.deepEqual(corpus.desks.notes.map((e) => e.id), [own.id])
    assert.equal(corpus.responses, null)
    assert.match(digest(corpus), /could not be read/)
    assert.ok(!digest(corpus).includes('  response:'))
  } finally { closeAll(); await relay.close() }
})

test('a short reply is printed with the post it answers, which stays out of the corpus', async () => {
  const { pull, digest } = await import('../scripts/corpus.mjs')
  const { closeAll } = await import('../scripts/nostr.mjs')
  const { fakeRelay, event } = await import('./fakerelay.mjs')
  const asked = []
  const parent = event(hex(90), { pubkey: SOMEBODY, content: 'nostr:npub1qqqq Is the relay down\nfor anyone else?' })
  const reply = event(hex(1), { pubkey: SOMEBODY, content: long, tags: [['e', parent.id, '', 'reply']] })
  const own = event(hex(2), { pubkey: hex(7), content: long })
  const answer = event(hex(3), { pubkey: hex(8), content: long, tags: [['e', own.id, '', 'root']] })
  const gm = event(hex(4), { pubkey: hex(9), content: 'GM', tags: [['e', own.id]] })
  const likes = [reply, own, answer].map((e, i) => event(hex(20 + i), { kind: 7, pubkey: hex(30), content: '+', tags: [['e', e.id]] }))
  const relay = await fakeRelay((filters, sub) => {
    const f = filters[0]
    asked.push(f)
    const list = f.ids ? [parent] : f['#e'] ? likes : f['#q'] || f['#a'] ? [] : f.kinds.includes(1) ? [reply, own, answer, gm] : []
    return [...list.map((e) => ['EVENT', sub, e]), ['EOSE', sub]]
  })
  try {
    const corpus = await pull({ relay: relay.url, observerHex: OBSERVER, until: 1_786_900_100 })
    const byId = asked.filter((f) => f.ids)
    assert.equal(byId.length, 1)
    assert.deepEqual(byId[0].ids, [parent.id], 'a post already in the corpus is not asked for')
    assert.match(byId[0].search, new RegExp(`^observer:${OBSERVER} filter:rank:gte:20$`))
    assert.deepEqual(corpus.desks.notes.map((e) => e.id), [reply.id, own.id, answer.id])
    assert.deepEqual(corpus.read, { events: 8, voices: 5 }, 'everything read counts, kept or not: four notes, three reactions, one parent')
    assert.match(digest(corpus), /The day: 3 of 8 events/)
    assert.equal(corpus.overlap, 4, 'the lens is measured on every note read, not on what was picked')
    const text = digest(corpus)
    assert.match(text, /  replying to npub1\S+: Is the relay down for anyone else\?/)
    assert.ok(text.includes(`  replying to [${own.id}], in this digest`))
    assert.ok(!text.includes(`[${parent.id}]`), 'no id to cite')
    assert.match(text, /Picked from the 4 best-ranked: left out are 1 very short replies, 0 posts nobody responded to/)
    assert.ok(!Object.values(corpus.desks).flat().some((e) => e.id === parent.id))
  } finally { closeAll(); await relay.close() }
})

test('articles and listings have their covers on the shortlist, a few of each, none of a thing sold', () => {
  const cover = (id, ...more) => ({ id, pubkey: 'a'.repeat(64), kind: 30023, content: '', tags: [['title', id], ['image', `https://ex.example/${id}.jpg`], ...more] })
  const art = shortlist({
    articles: Array.from({ length: 14 }, (_, i) => cover(`a${i}`)),
    classifieds: [cover('c1', ['status', 'sold']), cover('c2', ['status', 'active'])],
  }, {})
  assert.deepEqual(art.map((a) => a.eventId), [...Array.from({ length: 6 }, (_, i) => `a${i}`), 'c2'])
  assert.equal(art[6].desk, 'classifieds')
})

test('photo posts come before notes, the most answered first, two pictures at most from one post', () => {
  const pics = (id, count) => ({ id, pubkey: 'a'.repeat(64), kind: 1, content: '', tags: Array.from({ length: count }, (_, i) => ['imeta', `url https://ex.example/${id}-${i}.jpg`, 'm image/jpeg']) })
  const responses = { n1: { people: 3 }, n2: { people: 9 }, p1: { people: 1 }, p2: { people: 2 } }
  const art = shortlist({ notes: [pics('n1', 1), pics('n2', 4)], pictures: [pics('p1', 1), pics('p2', 1)] }, {}, undefined, responses)
  assert.deepEqual(art.map((a) => a.eventId), ['p2', 'p1', 'n2', 'n2', 'n1'])
})

test('a zap counts only from somebody known and trusted', async () => {
  const { countResponses, payersToCheck } = await import('../scripts/corpus.mjs')
  const post = { id: hex(1), pubkey: SOMEBODY, kind: 1, created_at: 1, content: long, tags: [] }
  const [friend, stranger] = [hex(4), hex(5)]
  const zap = (n, pubkey, ...tags) => ({ id: hex(100 + n), pubkey: hex(99), kind: 9735, created_at: 2, content: '', tags: [['e', post.id.toUpperCase()], ['description', JSON.stringify({ pubkey, tags })]] })
  const zaps = [zap(1, friend), zap(2, stranger), zap(3, hex(6), ['anon']), zap(4, hex(7), ['anon', 'x']), zap(5, 'junk')]
  assert.deepEqual([...payersToCheck(zaps)], [friend, stranger])
  assert.deepEqual([...payersToCheck(zaps, new Set([friend]))], [stranger])
  assert.equal(countResponses([post], zaps, new Set([stranger]))[post.id].people, 1)
  assert.equal(countResponses([post], zaps)[post.id].zapped, 2)
  assert.deepEqual(countResponses([post], zaps.slice(2)), {})
})

test('a comment on an article is shown under it by its address', async () => {
  const { pickAnswers, fit } = await import('../scripts/corpus.mjs')
  const article = { id: hex(1), pubkey: SOMEBODY, kind: 30023, created_at: 1, content: long, tags: [['d', 'a']] }
  const said = (n, ...tags) => ({ id: hex(n), pubkey: hex(50 + n), kind: 1111, created_at: 2, content: long, tags: [['a', `30023:${SOMEBODY}:a`], ...tags] })
  const comments = [said(2, ['k', '30023']), said(3, ['e', hex(77)], ['k', '30023']), said(4, ['e', hex(2)], ['k', '1111'])]
  const answers = pickAnswers([article], comments, OBSERVER, new Set([article.id]))
  assert.deepEqual(answers.map((e) => e.id), [2, 3].map(hex), 'one on an earlier version is, one on a comment is not')
  assert.deepEqual(fit({ articles: [article], answers }).kept.answers, answers)
})

test('answers give way so the digest stays in its budget', async () => {
  const { fit } = await import('../scripts/corpus.mjs')
  const post = (n, tags = []) => ({ id: hex(n), pubkey: SOMEBODY, kind: 1, created_at: 1, content: 'x'.repeat(400), tags })
  const notes = Array.from({ length: 350 }, (_, i) => post(i + 1))
  const answers = Array.from({ length: 900 }, (_, i) => post(1001 + i, [['e', hex(1 + (i % 350))]]))
  const { kept, trimmed, size } = fit({ notes, answers }, 260_000)
  assert.ok(size <= 260_000)
  assert.ok(kept.notes.length >= 300)
  assert.equal(kept.answers[0], answers[0], 'the best-ranked stay')
  assert.equal(trimmed.answers, 900 - kept.answers.length)
})

test('a picture in the text stands in for a cover that cannot be shown, and nothing sold is on the shortlist', () => {
  const article = { id: 'a', pubkey: SOMEBODY, kind: 30023, content: '![c](https://ex.example/c.jpg)', tags: [['image', 'http://ex.example/h.jpg']] }
  const sold = { id: 'b', pubkey: SOMEBODY, kind: 30402, content: '', tags: [['status', 'sold'], ['imeta', 'url https://ex.example/s.jpg', 'm image/jpeg']] }
  assert.deepEqual(shortlist({ articles: [article], classifieds: [sold] }, {}).map((a) => a.url), ['https://ex.example/c.jpg'])
})

test('a failed read of what was said of articles leaves the notes picked by theirs, and who paid a zap is ranked', async () => {
  const { pull, digest } = await import('../scripts/corpus.mjs')
  const { closeAll } = await import('../scripts/nostr.mjs')
  const { fakeRelay, event } = await import('./fakerelay.mjs')
  const [friend, stranger] = [hex(41), hex(42)]
  const [quiet, zapped, bought] = [1, 2, 3].map((n) => event(hex(n), { pubkey: hex(10 + n), content: long }))
  const article = event(hex(4), { kind: 30023, pubkey: hex(14), content: long, tags: [['d', 'a']] })
  const zap = (n, post, payer) => event(hex(n), { kind: 9735, pubkey: hex(99), content: '', tags: [['e', post.id], ['P', payer]] })
  const asked = []
  let busy = true
  const relay = await fakeRelay((filters, sub) => {
    const f = filters[0]
    asked.push(f)
    if (f['#a']) return [['CLOSED', sub, 'error: busy']]
    if (f['#e'] && busy) { busy = false; return [['CLOSED', sub, 'error: busy']] }
    const list = f['#e'] ? [zap(20, zapped, friend), zap(21, bought, stranger)]
      : f.kinds.includes(0) ? (f.search.startsWith('observer:') ? [event(hex(30), { kind: 0, pubkey: friend, content: '{}' })] : [])
        : f['#q'] || f['#t'] ? [] : f.kinds.includes(1) ? [quiet, zapped, bought] : f.kinds.includes(30023) ? [article] : []
    return [...list.map((e) => ['EVENT', sub, e]), ['EOSE', sub]]
  })
  try {
    const corpus = await pull({ relay: relay.url, observerHex: OBSERVER, until: 1_786_900_100 })
    assert.equal(asked.filter((f) => f['#e']).length, 2, 'asked once more')
    assert.deepEqual(corpus.desks.notes.map((e) => e.id), [zapped.id])
    assert.deepEqual(corpus.desks.articles.map((e) => e.id), [article.id])
    assert.match(digest(corpus), /response: couldn't be read/)
  } finally { closeAll(); await relay.close() }
})
