import test from 'node:test'
import assert from 'node:assert/strict'
import { createTripWithCover } from './createTripFlow.js'

test('cover failure preserves the created trip and does not repeat creation', async () => {
  let calls = 0
  const result = await createTripWithCover({
    create: async () => { calls++; return { data: { id: 42 } } },
    uploadCover: async (id, cover) => { assert.equal(id, 42); assert.equal(cover, 'image'); throw new Error('Upload unavailable') },
    payload: {}, cover: 'image',
  })
  assert.equal(calls, 1)
  assert.equal(result.trip.id, 42)
  assert.match(result.coverUploadError, /Trip created.*Upload unavailable/)
})
test('failed creation never attempts a cover upload', async () => {
  let uploaded = false
  await assert.rejects(createTripWithCover({
    create: async () => { throw new Error('Invalid trip') },
    uploadCover: async () => { uploaded = true }, payload: {}, cover: 'image',
  }), /Invalid trip/)
  assert.equal(uploaded, false)
})
test('optional cover is skipped when no image was chosen', async () => {
  const result = await createTripWithCover({
    create: async () => ({ data: { id: 42 } }),
    uploadCover: async () => assert.fail('No image selected'), payload: {}, cover: null,
  })
  assert.equal(result.coverUploadError, '')
  assert.equal(result.trip.id, 42)
})

test('automatic cover checkpoint is published before the photo provider runs', async () => {
  const calls=[]
  const result=await createTripWithCover({create:async()=>{calls.push('create');return {data:{id:7}}},onCreated:t=>calls.push(`saved:${t.id}`),prepareCover:async id=>{calls.push(`cover:${id}`);throw new Error('Provider timeout')},payload:{}})
  assert.deepEqual(calls,['create','saved:7','cover:7'])
  assert.equal(result.trip.id,7)
  assert.match(result.coverUploadError,/Provider timeout/)
})
test('retrying a saved trip only prepares its cover and returns saved theme metadata', async()=>{
  const ready={id:7,hasCoverImage:true,coverTheme:{bg:'#123456'}}
  const result=await createTripWithCover({previousTrip:{id:7},create:async()=>assert.fail('must not create again'),prepareCover:async id=>{assert.equal(id,7);return {data:ready}}})
  assert.equal(result.trip,ready);assert.equal(result.coverUploadError,'')
})
