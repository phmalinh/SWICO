const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')

function loadApi(fetch) {
  const source = fs.readFileSync(path.join(__dirname, '../src/services/api.js'), 'utf8')
    .replaceAll('import.meta.env', 'env')
    .replace(/^export \{[^\n]*\}\r?$/gm, '')
    .replace(/^export const /gm, 'const ')
  const context = vm.createContext({
    env: {}, Headers, FormData, AbortController, URLSearchParams, console, fetch,
    localStorage: { getItem: key => key === 'swico_token' ? 'Bearer leader-token' : null },
    window: { setTimeout, clearTimeout },
  })
  vm.runInContext(`${source}\nglobalThis.api = { productionApi, masterApi }`, context)
  return context.api
}

function excelFile() {
  return Object.assign(new Blob(['test']), { name: 'report.xlsx' })
}

test('production import sends the signed-in token with multipart data', async () => {
  let called = false
  const api = loadApi(async (url, options) => {
    called = true
    assert.match(url, /\/production-reports\/import$/)
    assert.equal(options.headers.get('Authorization'), 'Bearer leader-token')
    assert.equal(options.headers.has('Content-Type'), false)
    assert.ok(options.body instanceof FormData)
    assert.ok(options.body.get('file'))
    return { ok: true, headers: new Headers({ 'Content-Type': 'application/json' }), json: async () => [] }
  })
  await api.productionApi.importV9(excelFile())
  assert.equal(called, true)
})

test('public master data requests keep their existing anonymous behavior', async () => {
  const api = loadApi(async (url, options) => {
    assert.equal(options.headers.has('Authorization'), false)
    return { ok: true, headers: new Headers(), text: async () => '' }
  })
  await api.masterApi.getLines()
})

test('permission errors show the server reason instead of recommending admin', async () => {
  const reason = 'Only the responsible leader may confirm this report.'
  const api = loadApi(async () => ({ ok: false, status: 403, text: async () => reason }))
  await assert.rejects(api.productionApi.importV9(excelFile()), { message: reason })
})
