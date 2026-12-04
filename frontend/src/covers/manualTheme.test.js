import assert from 'node:assert/strict'
import test from 'node:test'
import { contrastRatio, manualTheme, THEME_PRESETS } from './manualTheme.js'

test('custom theme preview matches the backend palette, including exact background and rounding', () => {
  const samples = [
    ['#51443c', '#3a322d', '#cbc6c3', '#e0dad7'],
    ['#263d35', '#1d2b26', '#c1cdc9', '#d4e3de'],
    ['#263746', '#1d2831', '#bfc7ce', '#d2dce5'],
    ['#4d3b48', '#372c34', '#cac4c8', '#e0d7dd'],
    ['#292e31', '#1e2123', '#c5c7c9', '#d8dcde'],
    ['#173d43', '#132b2f', '#bbd0d3', '#cce7eb'],
    ['#223344', '#1b2530', '#bec7cf', '#d1dbe6'],
  ]
  for (const [bg, deep, soft, accent] of samples) assert.deepEqual(manualTheme(bg), { dominant: bg, bg, deep, soft, accent })
  assert.equal(manualTheme(' #51443C ').bg, '#51443c')
})

test('all eight suggested palettes keep text and controls readable', () => {
  assert.equal(THEME_PRESETS.length, 8)
  assert.equal(new Set(THEME_PRESETS.map(item => item.background)).size, 8)
  for (const preset of THEME_PRESETS) {
    const theme = manualTheme(preset.background)
    assert.ok(contrastRatio(theme.bg, '#f3efdf') >= 4.5, preset.name)
    assert.ok(contrastRatio(theme.bg, theme.soft) >= 4.5, preset.name)
    assert.ok(contrastRatio(theme.deep, theme.accent) >= 4.5, preset.name)
  }
})

test('unreadable and malformed colours are rejected without silently substituting another background', () => {
  for (const value of ['#ffffff', '#abcdef']) assert.throws(() => manualTheme(value), /darker background/)
  for (const value of ['red', '#fff', '#1234567', '#12zz00', '']) assert.throws(() => manualTheme(value), /six-digit/)
})
