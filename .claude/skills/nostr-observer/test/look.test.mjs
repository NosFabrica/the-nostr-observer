import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fetchPicture, toLookAt } from '../scripts/look.mjs'

const art = (n, desk = 'notes') => ({ id: `art-${n}`, url: `https://ex.example/${n}.jpg`, desk })
const answer = (bytes, status = 200) => async () => ({ ok: status === 200, status, arrayBuffer: async () => Uint8Array.from(bytes).buffer })

test('only pictures on the shortlist are looked at; with no ids, its photo posts', () => {
  const corpus = { art: [art(1), art(2, 'pictures'), art(3, 'pictures')] }
  assert.deepEqual(toLookAt(corpus, ['art-3', 'art-9', 'art-1', 'art-3', 'https://evil.example/x']).map((a) => a.id), ['art-3', 'art-1'])
  assert.deepEqual(toLookAt(corpus, []).map((a) => a.id), ['art-2', 'art-3'])
})

test('what comes back is a picture by its bytes, or it is not seen, and says why', async () => {
  const jpeg = await fetchPicture('u', { fetchImpl: answer([0xff, 0xd8, 0xff, 0xe0]) })
  assert.equal(jpeg.ext, 'jpg')
  assert.match((await fetchPicture('u', { fetchImpl: answer([0x3c, 0x73, 0x76, 0x67]) })).note, /not a picture/)
  assert.match((await fetchPicture('u', { fetchImpl: answer([], 404) })).note, /404/)
  assert.match((await fetchPicture('u', { fetchImpl: answer([0xff, 0xd8, 0xff, 0xe0]), max: 2 })).note, /too big/)
})
