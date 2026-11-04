const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { pathToFileURL } = require('node:url')
const { parse } = require('@babel/parser')
const { computed, ref } = require('vue')

const viewPath = path.join(__dirname, '../src/views/reports/ExportV9.vue')

test('the active search table includes both confirmation columns by default and with old preferences', () => {
  const router = fs.readFileSync(path.join(__dirname, '../src/router/index.js'), 'utf8')
  assert.match(router, /path: 'reports\/search'[^\n]+component: ExportV9View/)
  const view = fs.readFileSync(viewPath, 'utf8')
  const script = view.split('<script setup>')[1].split('</script>')[0]
  const names = ['columnVisibility', 'allColumns', 'visibleColumns', 'checkAll', 'isIndeterminate', 'loadColumnVisibility']
  const declarations = parse(script, { sourceType: 'module' }).program.body
    .filter(node => node.type === 'VariableDeclaration' && node.declarations.some(d => names.includes(d.id.name)))
    .map(node => script.slice(node.start, node.end)).join('\n')
  const state = new Function('computed', 'ref', 't', 'localStorage',
    `${declarations}; return { columnVisibility, visibleColumns, loadColumnVisibility }`)(
    computed, ref, key => key, { getItem: () => JSON.stringify({ date: false, evaluationLabel: true }) })
  for (const key of ['confirmationStatus', 'confirmedAt']) {
    assert.equal(state.columnVisibility.value[key], true)
    assert.ok(state.visibleColumns.value.some(column => column.key === key))
    assert.ok(view.includes(`isColVisible('${key}') && line.showReport`))
  }
  state.loadColumnVisibility()
  assert.equal(state.columnVisibility.value.date, false)
  assert.equal(state.columnVisibility.value.confirmationStatus, true)
  assert.equal(state.columnVisibility.value.confirmedAt, true)
  state.columnVisibility.value.confirmedAt = false
  assert.equal(state.visibleColumns.value.some(column => column.key === 'confirmedAt'), false)
})

test('confirmation date and time retain the existing format and empty state', async () => {
  const { formatConfirmationTime } = await import(pathToFileURL(path.join(__dirname, '../src/composables/useReportConfirmation.js')))
  assert.equal(formatConfirmationTime('2026-11-03T14:05:09'), '03/11/2026, 14:05:09')
  assert.equal(formatConfirmationTime(null), '-')
  assert.equal(formatConfirmationTime('invalid'), '-')
})
