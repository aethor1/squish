import { lengthOf, make } from "./days.js"

const colors = ["#e8476a", "#f9804b", "#ffb534", "#e3dc52", "#5695fa", "#33c1b5", "#74cf6c"]
export const INK = "#2a1f4a"
export const day = { mat: "#dce3f7", blank: "#f5f7ff", side: "#b7c1e2", text: "#232859", quiet: "#50588c" }
export const night = { mat: "#262a54", blank: "#3d437d", side: "#1a1d3f", text: "#eff1ff", quiet: "#b0b7e6" }

const read = (color, i) => parseInt(color.slice(1 + i * 2, 3 + i * 2), 16)
const mix = (a, b, t) => `#${[0, 1, 2].map(i => Math.round(read(a, i) + (read(b, i) - read(a, i)) * t).toString(16).padStart(2, "0")).join("")}`
const clamp = (value, low, high) => Math.max(low, Math.min(high, value))

export function faceColor(mood, skin) {
  if (mood === null) return skin.blank
  const low = Math.floor(clamp(mood, 0, 6))
  return mix(colors[low], colors[Math.min(6, low + 1)], mood - low)
}

export const sideColor = (mood, skin) => (mood === null ? skin.side : mix(faceColor(mood, skin), "#35206b", 0.34))

export function fit(canvas) {
  const ratio = Math.min(3, devicePixelRatio || 1)
  const [width, height] = [canvas.clientWidth, canvas.clientHeight]
  if (canvas.width !== Math.round(width * ratio)) canvas.width = Math.round(width * ratio)
  if (canvas.height !== Math.round(height * ratio)) canvas.height = Math.round(height * ratio)
  const pen = canvas.getContext("2d")
  pen.setTransform(ratio, 0, 0, ratio, 0, 0)
  pen.clearRect(0, 0, width, height)
  return { pen, width, height }
}

function box(pen, x, y, width, height, corner, color) {
  pen.fillStyle = color
  pen.beginPath()
  pen.roundRect(x, y, width, height, corner)
  pen.fill()
}

export function tile(pen, x, y, width, height, mood, skin, { press = 0, scale = 1, marked = false } = {}) {
  const w = width * scale * (1 + press * 0.06)
  const h = height * scale
  x -= (w - width) / 2
  y -= (h - height) / 2
  const depth = h * 0.2
  const sink = depth * clamp(press, -0.6, 0.92)
  const corner = Math.min(w, h) * 0.36
  box(pen, x, y + depth * 0.9 + sink * 0.5, w, h - depth * 0.9 - sink * 0.5, corner, sideColor(mood, skin))
  box(pen, x, y + sink, w, h - depth, corner, faceColor(mood, skin))
  box(pen, x + w * 0.16, y + h * 0.1 + sink, w * 0.46, h * 0.12, h * 0.06, mood === null ? "#ffffff24" : "#ffffff5c")
  if (!marked) return
  const out = Math.min(w, h) * 0.1
  pen.strokeStyle = skin.text
  pen.lineWidth = out * 1.1
  pen.beginPath()
  pen.roundRect(x - out, y - out + sink, w + out * 2, h + out * 2 - sink, corner + out)
  pen.stroke()
}

export function boardLayout(width, height, gap, sideways = width > height) {
  const [columns, rows] = sideways ? [31, 12] : [12, 31]
  const wide = (width - gap * (columns - 1)) / columns
  const tall = (height - gap * (rows - 1)) / rows
  return {
    wide,
    tall,
    x: (month, date) => (sideways ? date - 1 : month - 1) * (wide + gap),
    y: (month, date) => (sideways ? month - 1 : date - 1) * (tall + gap),
    dayAt(year, x, y) {
      const column = clamp(Math.floor((x + gap / 2) / (wide + gap)), 0, columns - 1)
      const row = clamp(Math.floor((y + gap / 2) / (tall + gap)), 0, rows - 1)
      const month = (sideways ? row : column) + 1
      return make(year, month, Math.min((sideways ? column : row) + 1, lengthOf(year, month)))
    },
  }
}

export function eachDay(year, visit) {
  for (let month = 1; month <= 12; month++) for (let date = 1; date <= lengthOf(year, month); date++) visit(month, date, make(year, month, date))
}

export function board(pen, x, y, width, height, gap, year, moodOf, skin) {
  const layout = boardLayout(width, height, gap)
  eachDay(year, (month, date, key) => tile(pen, x + layout.x(month, date), y + layout.y(month, date), layout.wide, layout.tall, moodOf(key), skin))
}

export function jelly(pen, width, height, { press = 0, finger = 0.5, color, mood, asleep = false, skin }) {
  const depth = height * 0.15
  const left = width * 0.03 * (1 - press)
  const right = width - left
  const top = height * (0.03 + 0.26 * press)
  const bottom = height - depth * (1 - 0.35 * press)
  const dent = height * 0.13 * press

  const shape = (shift, fill) => {
    const [t, b] = [top + shift, bottom + shift]
    const r = Math.min(height * 0.36, (b - t) * 0.48)
    const x = clamp(left + (right - left) * finger, left + r * 2.6, right - r * 2.6)
    const bulge = Math.min(width * 0.016 * press, (b - t - r * 2) * 0.4)
    pen.beginPath()
    pen.moveTo(left + r, t)
    pen.bezierCurveTo((left + r + x) / 2, t, (left + r + x) / 2, t + dent, x, t + dent)
    pen.bezierCurveTo((right - r + x) / 2, t + dent, (right - r + x) / 2, t, right - r, t)
    pen.bezierCurveTo(right - r * 0.3, t, right, t + r * 0.3, right, t + r)
    pen.quadraticCurveTo(right + bulge, (t + b) / 2, right, b - r)
    pen.bezierCurveTo(right, b - r * 0.3, right - r * 0.3, b, right - r, b)
    pen.lineTo(left + r, b)
    pen.bezierCurveTo(left + r * 0.3, b, left, b - r * 0.3, left, b - r)
    pen.quadraticCurveTo(left - bulge, (t + b) / 2, left, t + r)
    pen.bezierCurveTo(left, t + r * 0.3, left + r * 0.3, t, left + r, t)
    pen.fillStyle = fill
    pen.fill()
  }
  shape(height - bottom, sideColor(color, skin))
  shape(0, faceColor(color, skin))
  box(pen, left + height * 0.27, top + height * 0.09, width * 0.12, height * 0.055, height * 0.03, "#ffffff6b")

  const flat = 1 - 0.35 * press
  const cx = width / 2 + (finger - 0.5) * width * 0.16 * press
  const cy = (top + bottom) / 2 + dent * 0.35
  const eye = height * 0.062
  const smile = (mood - 3) / 3
  pen.strokeStyle = pen.fillStyle = asleep ? skin.quiet : INK
  pen.lineCap = pen.lineJoin = "round"
  for (const direction of [-1, 1]) {
    const ex = cx + height * 0.21 * direction
    const ey = cy - height * 0.08 * flat
    pen.lineWidth = height * 0.052
    pen.beginPath()
    if (asleep) {
      pen.moveTo(ex - eye * 1.3, ey)
      pen.quadraticCurveTo(ex, ey + eye * 1.7, ex + eye * 1.3, ey)
      pen.stroke()
      continue
    }
    pen.ellipse(ex, ey, eye, eye * 1.3 * Math.max(0.2, flat), 0, 0, Math.PI * 2)
    pen.fill()
    const worry = Math.max(0, -smile - 0.45)
    if (worry > 0) {
      pen.lineWidth = height * 0.044
      pen.beginPath()
      pen.moveTo(ex - eye * 1.4 * direction, ey - height * (0.13 + 0.1 * worry) * flat)
      pen.lineTo(ex + eye * 1.6 * direction, ey - height * 0.13 * flat)
      pen.stroke()
    }
  }
  const my = cy + height * 0.13 * flat
  const half = height * (asleep ? 0.05 : 0.13)
  const curve = asleep ? 0 : smile * height * 0.17 * flat
  pen.lineWidth = height * 0.052
  pen.beginPath()
  pen.moveTo(cx - half, my - curve * 0.35)
  pen.quadraticCurveTo(cx, my + curve, cx + half, my - curve * 0.35)
  if (!asleep && smile > 0.8) {
    pen.closePath()
    pen.fill()
  }
  pen.stroke()
}

export async function picture({ skin, year, moodOf, title, lines = [] }) {
  await document.fonts.load('800 100px "Bricolage"')
  const canvas = Object.assign(document.createElement("canvas"), { width: 1080, height: title ? 1920 : 1680 })
  const pen = canvas.getContext("2d")
  const edge = 90
  const write = (text, x, y, size, color) => {
    pen.fillStyle = color
    pen.font = `800 ${size}px Bricolage`
    pen.fillText(text, x, y)
  }
  pen.fillStyle = skin.mat
  pen.fillRect(0, 0, canvas.width, canvas.height)
  let top = 240
  if (title) {
    write(`My ${year}`, edge, 170, 48, skin.quiet)
    write(title, edge - 4, 285, 100, skin.text)
    lines.forEach((line, i) => write(line, edge, 385 + i * 66, 46, skin.text))
    top = 385 + lines.length * 66
  } else {
    write(year, edge - 6, 170, 120, skin.text)
  }
  pen.textAlign = "right"
  write("Squish", canvas.width - edge, title ? canvas.height - 60 : 170, 44, skin.quiet)
  board(pen, edge, top, canvas.width - edge * 2, canvas.height - top - (title ? 140 : edge), 9, year, moodOf, skin)
  return new Promise(resolve => canvas.toBlob(resolve, "image/png"))
}
