#!/usr/bin/env node
// The pictures that could stand at the top of the page, saved so they can be
// LOOKED AT before one is chosen. The digest has a picture's post, never the
// picture, and a photo post with no words could be a photograph or a joke.
//
// Ids in, files out: only pictures on `corpus.art` are fetched, the same
// allowlist embed.mjs and validate.mjs keep, and the bytes are checked by
// magic number, not by the server's word. The edition still cites `art-N`.
//
// Usage: node look.mjs art-3 art-14 … [--corpus corpus.json] [--out editions/look]
//        with no ids: every photo post on the shortlist.

import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import { sniff, PER_IMAGE_BYTES } from './embed.mjs'

/** The most pictures one look fetches: a choice for one place, not a gallery. */
export const MAX_LOOKED_AT = 8

const EXT = { 'image/jpeg': 'jpg', 'image/png': 'png', 'image/webp': 'webp', 'image/gif': 'gif' }

/** The shortlist's pictures for `ids`, or its photo posts when none are named. */
export function toLookAt (corpus, ids) {
  const art = corpus.art || []
  const asked = ids.length > 0 ? ids.map((id) => art.find((a) => a.id === id)).filter(Boolean) : art.filter((a) => a.desk === 'pictures')
  return [...new Set(asked)].slice(0, MAX_LOOKED_AT)
}

/** Fetch one picture; `{ bytes, ext }`, or `{ note }` saying why not. */
export async function fetchPicture (url, { fetchImpl = fetch, max = PER_IMAGE_BYTES } = {}) {
  try {
    const answer = await fetchImpl(url)
    if (!answer.ok) return { note: `host answered ${answer.status}` }
    const bytes = Buffer.from(await answer.arrayBuffer())
    const ext = EXT[sniff(bytes)]
    if (!ext) return { note: 'not a picture that can be opened here (checked by magic bytes)' }
    if (bytes.length > max) return { note: `${bytes.length.toLocaleString()} bytes is too big to open` }
    return { bytes, ext }
  } catch (error) {
    return { note: `could not fetch: ${error.message}` }
  }
}

async function main () {
  const args = process.argv.slice(2)
  const arg = (name, fallback) => {
    const at = args.indexOf(name)
    return at > -1 ? args.splice(at, 2)[1] : fallback
  }
  const corpus = JSON.parse(readFileSync(arg('--corpus', 'corpus.json'), 'utf8'))
  const out = arg('--out', 'editions/look')
  const pictures = toLookAt(corpus, args)
  mkdirSync(out, { recursive: true })
  const found = await Promise.all(pictures.map((a) => fetchPicture(a.url)))
  pictures.forEach((a, i) => {
    const { bytes, ext, note } = found[i]
    const file = join(out, `${a.id}.${ext}`)
    if (bytes) writeFileSync(file, bytes)
    console.log(`  ${a.id} · ${a.byline}${a.desk === 'pictures' ? ' · photo post' : ''}: ${bytes ? file : `NOT SEEN, ${note}`}`)
  })
  if (pictures.length === 0) console.log('  No picture to look at.')
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main().catch((error) => {
    console.error(`\n  Look failed: ${error.message}\n`)
    process.exit(3)
  })
}
