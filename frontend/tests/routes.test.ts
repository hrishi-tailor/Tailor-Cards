// Every page must be reachable by its address on Vercel, and unknown addresses must be a real 404.
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { test } from 'node:test'

const read = (path: string) => readFileSync(new URL(`../${path}`, import.meta.url), 'utf8')

const vercel = JSON.parse(read('vercel.json')) as { rewrites: { source: string; destination: string }[] }
const pages = vercel.rewrites.find((r) => r.destination === '/index.html')?.source.match(/^\/:page\(([^)]+)\)\/:rest\*$/)?.[1].split('|') ?? []
const routes = [...read('src/App.tsx').matchAll(/<Route\s+path="([^"]+)"/g)].map((m) => m[1])
const firstPart = (path: string) => path.split('/')[1]

test('every route in App.tsx is served by Vercel', () => {
  assert.ok(routes.length > 15, `only found ${routes.length} routes`)
  for (const route of routes) {
    if (route === '/' || route === '*') continue
    assert.ok(pages.includes(firstPart(route)), `${route} would be a 404: add it to the rewrite in vercel.json`)
  }
})

test('Vercel serves the app only for pages that exist', () => {
  for (const page of pages) assert.ok(routes.some((r) => firstPart(r) === page), `/${page} has no route in App.tsx`)
  assert.ok(routes.includes('*'), 'the not-found page is missing')
})

test('the sitemap lists only public pages that exist', () => {
  const paths = [...read('public/sitemap.xml').matchAll(/<loc>https:\/\/www\.tailorcards\.com([^<]*)<\/loc>/g)].map((m) => m[1])
  assert.ok(paths.includes('/shop') && paths.includes('/privacy'))
  for (const path of paths) {
    assert.ok(path === '/' || pages.includes(firstPart(path)), `${path} is not a page`)
    assert.notEqual(firstPart(path), 'admin')
  }
})

test('the link preview picture exists', () => {
  const image = read('index.html').match(/property="og:image" content="https:\/\/www\.tailorcards\.com\/([^"]+)"/)?.[1]
  assert.ok(image && existsSync(new URL(`../public/${image}`, import.meta.url)))
})
