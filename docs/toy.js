const colors = ["#e8476a", "#f9804b", "#ffb534", "#e3dc52", "#74cf6c", "#33c1b5", "#5695fa"]
const words = ["Awful", "Rough", "Meh", "Okay", "Good", "Great", "Amazing"]
const ink = "#2a1f4a"
const dark = matchMedia("(prefers-color-scheme: dark)")
const calm = matchMedia("(prefers-reduced-motion: reduce)")
const board = document.getElementById("board")
const tile = document.getElementById("tile")
const title = document.getElementById("title")
const today = new Date()
const year = today.getFullYear()
const slots = 12 * 31
const press = new Float32Array(slots)
const speed = new Float32Array(slots)
const grow = new Float32Array(slots)
const growSpeed = new Float32Array(slots)
const slot = (month, day) => month * 31 + day - 1
const now = slot(today.getMonth(), today.getDate())
const length = month => new Date(year, month + 1, 0).getDate()

const moods = new Array(slots).fill(null)
let seed = 7
const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647
let drift = 4
for (let month = 0; month < 12; month++) {
  for (let day = 1; day <= length(month); day++) {
    drift += (random() - 0.5) * 2.4 + (3.9 - drift) * 0.16
    if (slot(month, day) !== now) moods[slot(month, day)] = Math.max(0, Math.min(6, Math.round(drift)))
  }
}

let mood = null
let live = null
let finger = null
let thumb = 0.5
let squash = 0
let squashSpeed = 0
let held = false
let wave = null
let waveAge = 0
let last = 0
let running = false

document.getElementById("date").textContent = today.toLocaleDateString("en", { weekday: "long", month: "long", day: "numeric" })

function mix(a, b, t) {
  const read = (color, i) => parseInt(color.slice(1 + i * 2, 3 + i * 2), 16)
  return "#" + [0, 1, 2].map(i => Math.round(read(a, i) + (read(b, i) - read(a, i)) * t).toString(16).padStart(2, "0")).join("")
}

function face(value) {
  if (value === null) return dark.matches ? "#3d437d" : "#f5f7ff"
  const low = Math.min(6, Math.floor(value))
  return mix(colors[low], colors[Math.min(6, low + 1)], value - low)
}

function side(value) {
  if (value === null) return dark.matches ? "#1a1d3f" : "#b7c1e2"
  return mix(face(value), "#35206b", 0.34)
}

function fit(canvas) {
  const ratio = Math.min(3, devicePixelRatio || 1)
  const width = canvas.clientWidth
  const height = canvas.clientHeight
  if (canvas.width !== Math.round(width * ratio) || canvas.height !== Math.round(height * ratio)) {
    canvas.width = Math.round(width * ratio)
    canvas.height = Math.round(height * ratio)
  }
  const pen = canvas.getContext("2d")
  pen.setTransform(ratio, 0, 0, ratio, 0, 0)
  pen.clearRect(0, 0, width, height)
  return { pen, width, height }
}

function chunk(pen, x, y, width, height, value, sink = 0, scale = 1, marked = false) {
  const w = width * scale * (1 + sink * 0.06)
  const h = height * scale
  x -= (w - width) / 2
  y -= (h - height) / 2
  const depth = h * 0.2
  const drop = depth * Math.max(-0.6, Math.min(0.92, sink))
  const corner = Math.min(w, h) * 0.36
  const box = (left, top, wide, tall, round, color) => {
    pen.fillStyle = color
    pen.beginPath()
    pen.roundRect(left, top, wide, tall, round)
    pen.fill()
  }
  box(x, y + depth * 0.9 + drop * 0.5, w, h - depth * 0.9 - drop * 0.5, corner, side(value))
  box(x, y + drop, w, h - depth, corner, face(value))
  box(x + w * 0.16, y + h * 0.1 + drop, w * 0.46, h * 0.12, h * 0.06, value === null ? "#ffffff24" : "#ffffff5c")
  if (marked) {
    pen.strokeStyle = dark.matches ? "#eff1ff" : "#232859"
    pen.lineWidth = h * 0.11
    pen.beginPath()
    pen.roundRect(x - h * 0.1, y - h * 0.1 + drop, w + h * 0.2, h * 1.2 - drop, corner + h * 0.1)
    pen.stroke()
  }
}

const grid = () => {
  const gap = 3
  const edge = 4
  const width = (board.clientWidth - edge * 2 - gap * 11) / 12
  const height = (board.clientHeight - edge * 2 - gap * 30) / 31
  return { gap, edge, width, height, x: month => edge + month * (width + gap), y: day => edge + (day - 1) * (height + gap) }
}

function drawBoard() {
  const { pen } = fit(board)
  const g = grid()
  const raised = []
  const one = (month, day) => {
    const i = slot(month, day)
    chunk(pen, g.x(month), g.y(day), g.width, g.height, moods[i], press[i], 1 + grow[i], i === now)
  }
  for (let month = 0; month < 12; month++) {
    for (let day = 1; day <= length(month); day++) {
      if (slot(month, day) === now || grow[slot(month, day)] > 0.02) raised.push([month, day])
      else one(month, day)
    }
  }
  raised.forEach(([month, day]) => one(month, day))
}

function drawTile() {
  const { pen, width, height: full } = fit(tile)
  const height = full - 24
  const value = live ?? mood
  const smile = ((value ?? 3) - 3) / 3
  const depth = height * 0.15
  const left = width * 0.03 * (1 - squash)
  const right = width - left
  const top = height * (0.03 + 0.26 * squash)
  const bottom = height - depth * (1 - 0.35 * squash)
  const dent = height * 0.13 * squash

  const shape = shift => {
    const t = top + shift
    const b = bottom + shift
    const r = Math.min(height * 0.36, (b - t) * 0.48)
    const x = Math.max(left + r * 2.6, Math.min(right - r * 2.6, left + (right - left) * thumb))
    const bulge = Math.min(width * 0.016 * squash, (b - t - r * 2) * 0.4)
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
    pen.closePath()
    pen.fill()
  }
  pen.fillStyle = side(value)
  shape(height - bottom)
  pen.fillStyle = face(value)
  shape(0)
  pen.fillStyle = "#ffffff6b"
  pen.beginPath()
  pen.roundRect(left + height * 0.27, top + height * 0.09, width * 0.12, height * 0.055, height * 0.03)
  pen.fill()

  const flat = 1 - 0.35 * squash
  const cx = width / 2 + (thumb - 0.5) * width * 0.16 * squash
  const cy = (top + bottom) / 2 + dent * 0.35
  const eye = height * 0.062
  pen.strokeStyle = pen.fillStyle = value === null && dark.matches ? "#b0b7e6" : ink
  pen.lineCap = pen.lineJoin = "round"
  for (const direction of [-1, 1]) {
    const ex = cx + height * 0.21 * direction
    const ey = cy - height * 0.08 * flat
    pen.lineWidth = height * 0.052
    pen.beginPath()
    if (value === null) {
      pen.moveTo(ex - eye * 1.3, ey)
      pen.quadraticCurveTo(ex, ey + eye * 1.7, ex + eye * 1.3, ey)
      pen.stroke()
    } else {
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
  }
  const my = cy + height * 0.13 * flat
  const half = height * (value === null ? 0.05 : 0.13)
  const curve = value === null ? 0 : smile * height * 0.17 * flat
  pen.lineWidth = height * 0.052
  pen.beginPath()
  pen.moveTo(cx - half, my - curve * 0.35)
  pen.quadraticCurveTo(cx, my + curve, cx + half, my - curve * 0.35)
  if (value !== null && smile > 0.8) {
    pen.closePath()
    pen.fill()
  }
  pen.stroke()

  const step = width / 7
  for (let i = 0; i < 7; i++) {
    const big = value !== null && Math.round(value) === i
    const w = big ? 26 : 16
    const h = big ? 15 : 10
    chunk(pen, step * (i + 0.5) - w / 2, full - 8.6 - h / 2, w, h, i)
  }
}

function step(dt) {
  const g = grid()
  const pitch = Math.max(g.width, g.height)
  const before = waveAge
  waveAge += dt
  let moving = false
  for (let month = 0; month < 12; month++) {
    for (let day = 1; day <= length(month); day++) {
      const i = slot(month, day)
      const away = ([m, d]) => Math.hypot(g.x(m) - g.x(month), g.y(d) - g.y(day)) / pitch
      const target = finger ? Math.max(0, 1 - away(finger) / 2.4) : 0
      if (wave) {
        const arrives = away(wave) * 0.03
        if (arrives >= before && arrives < waveAge) speed[i] += 15 * Math.exp(-away(wave) / 9)
      }
      speed[i] += ((target - press[i]) * 460 - speed[i] * 15) * dt
      press[i] += speed[i] * dt
      growSpeed[i] += (-grow[i] * 380 - growSpeed[i] * 14) * dt
      grow[i] += growSpeed[i] * dt
      if (Math.abs(target - press[i]) + Math.abs(grow[i]) > 0.004 || Math.abs(speed[i]) + Math.abs(growSpeed[i]) > 0.04) moving = true
    }
  }
  if (wave && waveAge > 1.6) wave = null
  const goal = held ? 1 : 0
  squashSpeed += ((goal - squash) * (held ? 900 : 340) - squashSpeed * (held ? 33 : 9)) * dt
  squash += squashSpeed * dt
  if (Math.abs(goal - squash) > 0.002 || Math.abs(squashSpeed) > 0.02) moving = true
  return moving || wave !== null
}

function frame(time) {
  const dt = Math.min(0.032, last ? (time - last) / 1000 : 0.008)
  last = time
  step(dt / 2)
  running = step(dt / 2)
  drawBoard()
  drawTile()
  if (running) requestAnimationFrame(frame)
}

function wake() {
  if (running) return
  running = true
  last = 0
  requestAnimationFrame(frame)
}

function commit(value) {
  mood = value
  moods[now] = value
  title.textContent = words[value]
  tile.setAttribute("aria-valuenow", value + 1)
  tile.setAttribute("aria-valuetext", words[value])
  if (!calm.matches) {
    grow[now] = 1.3
    growSpeed[now] = 0
    wave = [today.getMonth(), today.getDate()]
    waveAge = 0
  }
  wake()
}

function slide(event) {
  thumb = Math.max(0, Math.min(1, event.offsetX / tile.clientWidth))
  live = Math.max(0, Math.min(6, thumb * 7 - 0.5))
  title.textContent = words[Math.round(live)]
  wake()
}

tile.addEventListener("pointerdown", event => {
  tile.setPointerCapture(event.pointerId)
  held = true
  slide(event)
})
tile.addEventListener("pointermove", event => held && slide(event))
tile.addEventListener("pointerup", () => {
  if (!held) return
  held = false
  const value = Math.round(live)
  live = null
  commit(value)
})
tile.addEventListener("pointercancel", () => {
  held = false
  live = null
  title.textContent = mood === null ? "Try it" : words[mood]
  wake()
})
tile.addEventListener("keydown", event => {
  const turn = { ArrowLeft: -1, ArrowDown: -1, ArrowRight: 1, ArrowUp: 1 }[event.key]
  if (!turn) return
  event.preventDefault()
  commit(Math.max(0, Math.min(6, (mood ?? 3) + turn)))
})

function poke(event) {
  const g = grid()
  const month = Math.max(0, Math.min(11, Math.floor((event.offsetX - g.edge) / (g.width + g.gap))))
  const day = Math.max(1, Math.min(length(month), Math.floor((event.offsetY - g.edge) / (g.height + g.gap)) + 1))
  finger = [month, day]
  wake()
}
board.addEventListener("pointerdown", event => {
  board.setPointerCapture(event.pointerId)
  poke(event)
})
board.addEventListener("pointermove", event => (event.pointerType === "mouse" || finger) && poke(event))
for (const name of ["pointerup", "pointercancel", "pointerleave"]) {
  board.addEventListener(name, event => {
    if (name === "pointerup" && event.pointerType === "mouse") return
    finger = null
    wake()
  })
}

new ResizeObserver(wake).observe(document.querySelector(".toy"))
dark.addEventListener("change", wake)
wake()
