// Keep this small conversion in step with CoverPalette.fromBackground so the
// unsaved page preview uses the same colours as the server's saved palette.
export const THEME_PRESETS = [
  { name: 'Warm taupe', background: '#51443c' },
  { name: 'Clay', background: '#644b46' },
  { name: 'Forest', background: '#304b43' },
  { name: 'Slate blue', background: '#3d4e63' },
  { name: 'Plum', background: '#57445c' },
  { name: 'Charcoal', background: '#3f3b3a' },
  { name: 'Deep teal', background: '#284d52' },
  { name: 'Dusty rose', background: '#684956' },
]

function rgb(hex) { return [1, 3, 5].map(offset => parseInt(hex.slice(offset, offset + 2), 16)) }

function luminance(hex) {
  const channels = rgb(hex).map(channel => {
    const value = channel / 255
    return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4
  })
  return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722
}

export function contrastRatio(first, second) {
  const a = luminance(first), b = luminance(second)
  return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05)
}

function toHsl(hex) {
  const [r, g, b] = rgb(hex).map(channel => channel / 255)
  const max = Math.max(r, g, b), min = Math.min(r, g, b), difference = max - min
  const lightness = (max + min) / 2
  if (difference === 0) return [0, 0, lightness]
  const saturation = difference / (1 - Math.abs(2 * lightness - 1))
  const hue = max === r ? ((g - b) / difference + (g < b ? 6 : 0)) / 6
    : max === g ? ((b - r) / difference + 2) / 6 : ((r - g) / difference + 4) / 6
  return [hue, saturation, lightness]
}

function fromHsl(hue, saturation, lightness) {
  const chroma = (1 - Math.abs(2 * lightness - 1)) * saturation
  const segment = hue * 6
  const secondary = chroma * (1 - Math.abs(segment % 2 - 1))
  const values = segment < 1 ? [chroma, secondary, 0] : segment < 2 ? [secondary, chroma, 0]
    : segment < 3 ? [0, chroma, secondary] : segment < 4 ? [0, secondary, chroma]
      : segment < 5 ? [secondary, 0, chroma] : [chroma, 0, secondary]
  const offset = lightness - chroma / 2
  return '#' + values.map(value => Math.round((value + offset) * 255).toString(16).padStart(2, '0')).join('')
}

function readableTint(hue, saturation, lightness, background) {
  let tint = fromHsl(hue, saturation, lightness)
  while (contrastRatio(tint, background) < 4.5 && lightness < 0.98) {
    lightness += 0.005
    tint = fromHsl(hue, saturation, lightness)
  }
  return tint
}

export function manualTheme(background) {
  const bg = background.trim().toLowerCase()
  if (!/^#[0-9a-f]{6}$/.test(bg)) throw new Error('Enter a six-digit colour, such as #51443c.')
  if (contrastRatio(bg, '#f3efdf') < 4.5) throw new Error('Choose a darker background so the page text stays readable.')
  const [hue, saturation, lightness] = toHsl(bg)
  return {
    dominant: bg,
    bg,
    deep: fromHsl(hue, saturation * 0.85, lightness * 0.73),
    soft: readableTint(hue, Math.min(saturation, 0.58) * 0.45, 0.78, bg),
    accent: readableTint(hue, Math.min(saturation, 0.58) * 0.9, 0.86, bg),
  }
}
