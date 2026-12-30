import { FIRST_YEAR, MOODS, add, between, dateOf, decodeDays, encodeDays, lengthOf, longDate, make, monthOf, squishDay, yearOf } from "./days.js"
import { boardLayout, day as dayskin, eachDay, fit, jelly, night, picture, tile } from "./draw.js"
import { attachFile, clearPhotos, photosOn, removePhoto, savePhoto } from "./photos.js"
import { RECAP_NEEDS, makeRecap } from "./recap.js"
import { sampleDays } from "./sample.js"
import { openStory } from "./story.js"

const $ = id => document.getElementById(id)
const dark = matchMedia("(prefers-color-scheme: dark)")
const calm = matchMedia("(prefers-reduced-motion: reduce)")
const skin = () => (dark.matches ? night : dayskin)
const clamp = (value, low, high) => Math.max(low, Math.min(high, value))
const plural = (count, word) => `${count} ${word}${count === 1 ? "" : "s"}`
const KEY = "squish.days"
const MARGIN = 18
const GAP = 3

let today = squishDay()
let days = {}
let selected = today
let live = null
let hint = null
let undoable = null
let shownUntil = null
let playing = 0
let photos = []

function readDays() {
  const text = localStorage.getItem(KEY)
  return text === null ? null : decodeDays(text)
}

function save() {
  try {
    localStorage.setItem(KEY, encodeDays(days))
  } catch {
    tell("That change didn't save. This browser is blocking or out of storage.")
  }
}

function ask(text, yes) {
  $("ask-text").textContent = text
  $("ask-yes").textContent = yes ?? "OK"
  $("ask-no").hidden = !yes
  $("ask").returnValue = ""
  $("ask").showModal()
  return new Promise(resolve => $("ask").addEventListener("close", () => resolve($("ask").returnValue === "yes"), { once: true }))
}
const tell = text => ask(text)

const slots = 12 * 31
const press = new Float32Array(slots)
const speed = new Float32Array(slots)
const grow = new Float32Array(slots)
const growSpeed = new Float32Array(slots)
const slot = day => (monthOf(day) - 1) * 31 + dateOf(day) - 1
const thumb = { at: 0.5, press: 0, speed: 0, held: false, breath: 0, mood: 3 }
let finger = null
let wave = null
let waveAge = 0
let running = false
let last = 0

function layout() {
  const board = $("board")
  const sideways = board.clientWidth > board.clientHeight
  const [left, top] = sideways ? [MARGIN, 4] : [4, MARGIN]
  return { ...boardLayout(board.clientWidth - left - 4, board.clientHeight - top - 4, GAP, sideways), left, top, sideways }
}

function splash(day, strength = 1) {
  if (calm.matches) return wake()
  grow[slot(day)] = 1.3 * strength
  growSpeed[slot(day)] = 0
  wave = { day, strength }
  waveAge = 0
  wake()
}

function step(dt, board) {
  const pitch = Math.max(board.wide, board.tall)
  const spot = day => [board.x(monthOf(day), dateOf(day)), board.y(monthOf(day), dateOf(day))]
  const [fingerSpot, waveSpot] = [finger && spot(finger), wave && spot(wave.day)]
  const before = waveAge
  waveAge += dt
  let moving = false
  eachDay(yearOf(selected), (month, date) => {
    const i = (month - 1) * 31 + date - 1
    const away = ([x, y]) => Math.hypot(x - board.x(month, date), y - board.y(month, date)) / pitch
    const target = fingerSpot ? Math.max(0, 1 - away(fingerSpot) / 2.4) : 0
    if (waveSpot) {
      const distance = away(waveSpot)
      if (distance * 0.03 >= before && distance * 0.03 < waveAge) speed[i] += 15 * wave.strength * Math.exp(-distance / 9)
    }
    speed[i] += ((target - press[i]) * 460 - speed[i] * 15) * dt
    press[i] += speed[i] * dt
    growSpeed[i] += (-grow[i] * 380 - growSpeed[i] * 14) * dt
    grow[i] += growSpeed[i] * dt
    if (Math.abs(target - press[i]) + Math.abs(grow[i]) > 0.004 || Math.abs(speed[i]) + Math.abs(growSpeed[i]) > 0.04) moving = true
  })
  if (wave && waveAge > 1.6) wave = null

  const goal = thumb.held ? 1 : 0
  thumb.speed += ((goal - thumb.press) * (thumb.held ? 900 : 340) - thumb.speed * (thumb.held ? 33 : 9)) * dt
  thumb.press += thumb.speed * dt
  const mood = live ?? days[shownUntil ?? selected]?.mood ?? 3
  thumb.mood += (mood - thumb.mood) * Math.min(1, dt * 16)
  if (Math.abs(goal - thumb.press) > 0.002 || Math.abs(thumb.speed) > 0.02 || Math.abs(mood - thumb.mood) > 0.01) moving = true
  if (thumb.breath > 0) thumb.breath = Math.max(0, thumb.breath - dt)
  return moving || wave !== null || thumb.breath > 0
}

function drawBoard(board) {
  const { pen } = fit($("board"))
  const year = yearOf(selected)
  pen.fillStyle = skin().quiet
  pen.font = "800 11px Bricolage"
  pen.textAlign = "center"
  for (let month = 1; month <= 12; month++) {
    const letter = "JFMAMJJASOND"[month - 1]
    if (board.sideways) pen.fillText(letter, 7, board.top + board.y(month, 1) + board.tall / 2 + 4)
    else pen.fillText(letter, board.left + board.x(month, 1) + board.wide / 2, 11)
  }
  const raised = []
  const one = (month, date, day) => {
    const i = (month - 1) * 31 + date - 1
    const mood = shownUntil !== null && day > shownUntil ? null : days[day]?.mood ?? null
    tile(pen, board.left + board.x(month, date), board.top + board.y(month, date), board.wide, board.tall, mood, skin(), {
      press: press[i], scale: 1 + grow[i], marked: day === selected && shownUntil === null,
    })
  }
  eachDay(year, (...tileAt) => (tileAt[2] === selected || Math.abs(grow[slot(tileAt[2])]) > 0.02 ? raised.push(tileAt) : one(...tileAt)))
  raised.forEach(tileAt => one(...tileAt))
}

function drawTile() {
  const { pen, width, height } = fit($("tile"))
  const strip = 24
  const mood = live ?? days[shownUntil ?? selected]?.mood ?? null
  const breath = mood === null ? 0.065 * (1 - Math.cos((thumb.breath * Math.PI * 2) / 3)) : 0
  jelly(pen, width, height - strip, {
    press: thumb.press + breath, finger: thumb.at, color: mood === null ? null : live ?? thumb.mood, mood: thumb.mood, asleep: mood === null, skin: skin(),
  })
  for (let i = 0; i < 7; i++) {
    const [w, h] = mood !== null && Math.round(mood) === i ? [26, 15] : [16, 10]
    tile(pen, (width / 7) * (i + 0.5) - w / 2, height - 9 - h / 2, w, h, i, skin())
  }
}

function frame(time) {
  const dt = last ? Math.min(0.032, (time - last) / 1000) : 0.008
  last = time
  const board = layout()
  step(dt / 2, board)
  running = step(dt / 2, board)
  drawBoard(board)
  drawTile()
  if (running) requestAnimationFrame(frame)
}

function wake() {
  if (running) return
  running = true
  last = 0
  requestAnimationFrame(frame)
}

function say() {
  const day = shownUntil ?? selected
  const mood = days[day]?.mood
  $("title").textContent = live !== null ? MOODS[Math.round(live)] : hint ?? (mood !== undefined ? MOODS[mood] : day === today ? "How was today?" : "How was this day?")
  $("date").textContent = longDate(day)
}

function render() {
  const year = yearOf(selected)
  const colored = Object.keys(days).filter(day => yearOf(day) === year).length
  const mood = days[selected]?.mood
  $("year").textContent = year
  $("before").disabled = year <= FIRST_YEAR
  $("after").disabled = year >= yearOf(today)
  $("jump").textContent = selected !== today ? "Today" : "Recap"
  say()
  $("board").setAttribute("aria-valuemax", between(make(year, 1, 1), make(year, 12, 31)) + 1)
  $("board").setAttribute("aria-valuenow", between(make(year, 1, 1), selected) + 1)
  $("board").setAttribute("aria-valuetext", `${longDate(selected)}, ${year}. ${mood === undefined ? "Not colored yet" : MOODS[mood]}. ${days[selected]?.note ?? ""}`)
  $("tile").setAttribute("aria-valuenow", (mood ?? 3) + 1)
  $("tile").setAttribute("aria-valuetext", mood === undefined ? "Not colored yet" : MOODS[mood])
  const note = shownUntil ? "" : days[selected]?.note ?? ""
  if ($("note").value !== note) $("note").value = note
  $("note").disabled = mood === undefined || shownUntil !== null
  $("note").placeholder = shownUntil ? `Playing ${year}` : mood === undefined ? "Squish the tile to color this day" : "A few words about why"
  $("action").textContent = shownUntil ? "Stop" : undoable ? "Undo" : "Clear"
  $("action").hidden = !shownUntil && !undoable && mood === undefined
  $("photos").hidden = shownUntil !== null
  const item = name => $("menu").querySelector(`[data-do=${name}]`)
  item("recap").textContent = `See your ${year} recap`
  item("play").textContent = `Play ${year}`
  item("share").textContent = `Share ${year} as a picture`
  item("empty").textContent = Object.keys(days).length ? "Start with an empty board" : "Fill it with a made-up year"
  item("play").disabled = item("share").disabled = colored === 0
  wake()
}

let hintTimer
function flash(text) {
  hint = text
  clearTimeout(hintTimer)
  hintTimer = setTimeout(() => {
    hint = null
    say()
  }, 2600)
  say()
}

function stop() {
  playing++
  shownUntil = null
}

function select(day) {
  if (yearOf(day) < FIRST_YEAR || day > today) return
  stop()
  hint = undoable = null
  const changed = day !== selected
  selected = day
  if (days[day] === undefined) thumb.breath = calm.matches ? 0 : 12
  render()
  if (changed) showPhotos()
}

function setDay(day, value) {
  if (value) days[day] = value
  else delete days[day]
  save()
}

function color(mood) {
  const before = days[selected]
  setDay(selected, { mood, note: before?.note ?? "" })
  undoable = before && before.mood !== mood ? before : null
  hint = null
  splash(selected)
  render()
}

async function play() {
  const year = yearOf(selected)
  const colored = Object.keys(days).filter(day => yearOf(day) === year).sort()
  stop()
  const turn = playing
  const wait = time => new Promise(resolve => setTimeout(resolve, time))
  const beat = clamp(7000 / colored.length, 18, 220)
  shownUntil = add(colored[0], -1)
  render()
  await wait(400)
  for (const day of colored) {
    if (turn !== playing) return
    shownUntil = day
    if (!calm.matches) grow[slot(day)] = 0.7
    say()
    wake()
    await wait(beat)
  }
  await wait(500)
  if (turn !== playing) return
  stop()
  splash(colored.at(-1), 0.7)
  render()
}

async function sharePicture(options, name) {
  const blob = await picture({ skin: skin(), moodOf: day => days[day]?.mood ?? null, ...options })
  const file = new File([blob], name, { type: "image/png" })
  try {
    if (navigator.canShare?.({ files: [file] })) return await navigator.share({ files: [file] })
  } catch (error) {
    if (error.name === "AbortError") return
  }
  download(blob, name)
}

function download(blob, name) {
  const link = Object.assign(document.createElement("a"), { href: URL.createObjectURL(blob), download: name })
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 10_000)
}

function recap() {
  const year = yearOf(selected)
  const made = makeRecap(year, days)
  if (made) return openStory(made, { skin: skin(), calm: calm.matches, share: options => sharePicture({ year, ...options }, `squish-${year}-recap.png`) })
  const left = RECAP_NEEDS - Object.keys(days).filter(day => yearOf(day) === year).length
  flash(`Color ${left} more ${left === 1 ? "day" : "days"} first`)
}

async function fill() {
  const sample = sampleDays(today)
  days = sample.days
  save()
  try {
    for (const { day, name } of sample.photos) await savePhoto(day, await (await fetch(`sample/${name}.svg`)).blob())
  } catch (error) {
    console.warn("Sample photos didn't load", error)
  }
}

async function empty() {
  const filled = Object.keys(days).length > 0
  if (filled && !(await ask("Remove every day, note and photo from this browser?", "Remove everything"))) return
  if (filled) {
    days = {}
    save()
    await clearPhotos().catch(() => {})
  } else {
    await fill()
  }
  selected = today
  select(today)
  showPhotos()
}

async function loadBackup(file) {
  let loaded
  try {
    loaded = Object.entries(decodeDays(await file.text())).filter(([day]) => day <= today && yearOf(day) >= FIRST_YEAR)
  } catch {
    return tell("That file isn't a Squish backup.")
  }
  if (!loaded.length) return tell("That backup has no colored days in it.")
  const clashes = loaded.filter(([day, { mood, note }]) => days[day] && (days[day].mood !== mood || days[day].note !== note)).length
  const effect = clashes ? `This replaces ${plural(clashes, "day")} already on your board.` : "Nothing already on your board will change."
  if (!(await ask(`Load ${plural(loaded.length, "day")}? ${effect}`, "Load"))) return
  Object.assign(days, Object.fromEntries(loaded))
  save()
  undoable = null
  splash(selected)
  render()
}

const menu = {
  recap,
  play,
  share: () => sharePicture({ year: yearOf(selected) }, `squish-${yearOf(selected)}.png`),
  save: () => download(new Blob([encodeDays(days)], { type: "application/json" }), `squish-backup-${today}.json`),
  load: () => $("pick-backup").click(),
  empty,
}

async function showPhotos() {
  const day = selected
  let found = []
  try {
    found = await photosOn(day)
  } catch (error) {
    console.warn("Photos aren't available here", error)
  }
  if (day !== selected) return
  photos.forEach(({ url }) => URL.revokeObjectURL(url))
  photos = found.map(({ id, blob }) => ({ id, url: URL.createObjectURL(blob) }))
  const count = plural(photos.length, "photo")
  $("photos").setAttribute("aria-label", photos.length ? `${count} on this day` : "Attach photos from this day")
  $("thumb").style.backgroundImage = photos.length ? `url(${photos.at(-1).url})` : ""
  $("thumb").classList.toggle("none", !photos.length)
  $("count").hidden = photos.length < 2
  $("count").textContent = photos.length
  $("album-date").textContent = longDate(day)
  $("remove-all").hidden = photos.length < 2
  $("remove-all").textContent = `Remove all ${photos.length}`
  $("grid").replaceChildren(...photos.map(({ url }, i) => {
    const button = document.createElement("button")
    button.style.backgroundImage = `url(${url})`
    button.setAttribute("aria-label", `Photo ${i + 1} of ${photos.length}`)
    button.onclick = () => view(i)
    return button
  }))
}

let viewed = 0
let sure = false
function view(i) {
  if (!photos.length) return $("viewer").close()
  viewed = clamp(i, 0, photos.length - 1)
  sure = false
  $("viewed").src = photos[viewed].url
  $("viewed").alt = `Photo ${viewed + 1} of ${photos.length}`
  $("viewer-count").textContent = `${viewed + 1} of ${photos.length}`
  $("viewer-before").disabled = viewed === 0
  $("viewer-after").disabled = viewed === photos.length - 1
  $("viewer-remove").textContent = "Remove"
  if (!$("viewer").open) $("viewer").showModal()
}

$("photos").onclick = () => $("album").showModal()
$("attach").onclick = () => $("pick-photos").click()
$("pick-photos").onchange = async event => {
  const files = [...event.target.files]
  event.target.value = ""
  $("attach").disabled = true
  let missed = 0
  for (const file of files) await attachFile(selected, file).catch(() => missed++)
  $("attach").disabled = false
  await showPhotos()
  if (missed) tell(`${plural(missed, "photo")} didn't attach. This browser couldn't read or store ${missed === 1 ? "it" : "them"}.`)
}
$("remove-all").onclick = async () => {
  if (!(await ask(`Remove ${plural(photos.length, "photo")} from this day? Your original files aren't touched.`, "Remove"))) return
  for (const { id } of photos) await removePhoto(id)
  showPhotos()
}
$("viewer-close").onclick = () => $("viewer").close()
$("viewer-before").onclick = () => view(viewed - 1)
$("viewer-after").onclick = () => view(viewed + 1)
$("viewer-remove").onclick = async () => {
  if (!sure) {
    sure = true
    $("viewer-remove").textContent = "Click again to remove it"
    return
  }
  await removePhoto(photos[viewed].id)
  await showPhotos()
  view(viewed)
}

$("before").onclick = () => select(make(yearOf(selected) - 1, 12, 31))
$("after").onclick = () => select(yearOf(selected) + 1 === yearOf(today) ? today : make(yearOf(selected) + 1, 12, 31))
$("jump").onclick = () => (selected !== today ? select(today) : recap())
$("more").onclick = () => $("menu").showModal()
$("menu").onclick = event => {
  const action = menu[event.target.dataset.do]
  if (!action) return
  $("menu").close()
  action()
}
$("pick-backup").onchange = event => {
  const [file] = event.target.files
  event.target.value = ""
  if (file) loadBackup(file)
}
for (const id of ["menu", "album"]) $(id).addEventListener("click", event => event.target === $(id) && $(id).close())

$("note").oninput = event => {
  setDay(selected, { ...days[selected], note: event.target.value })
  undoable = null
  render()
}
$("action").onclick = () => {
  if (shownUntil) {
    stop()
  } else if (undoable) {
    setDay(selected, undoable)
    undoable = null
    splash(selected)
  } else {
    undoable = days[selected]
    setDay(selected, null)
  }
  render()
}

const tileCanvas = $("tile")
function slide(event) {
  thumb.at = clamp(event.offsetX / tileCanvas.clientWidth, 0, 1)
  const before = live === null ? null : Math.round(live)
  live = clamp(thumb.at * 7 - 0.5, 0, 6)
  if (Math.round(live) !== before) {
    navigator.vibrate?.(6)
    say()
  }
  wake()
}
function release(mood) {
  thumb.held = false
  if (live !== null) thumb.mood = live
  live = null
  if (mood === null) render()
  else color(mood)
}
tileCanvas.onpointerdown = event => {
  if (event.button !== 0) return
  tileCanvas.setPointerCapture(event.pointerId)
  if (shownUntil) {
    stop()
    render()
  }
  $("note").blur()
  thumb.held = true
  slide(event)
}
tileCanvas.onpointermove = event => thumb.held && slide(event)
tileCanvas.onpointerup = () => thumb.held && release(Math.round(live))
tileCanvas.onpointercancel = () => thumb.held && release(null)
tileCanvas.onkeydown = event => {
  const turn = { ArrowLeft: -1, ArrowDown: -1, ArrowRight: 1, ArrowUp: 1 }[event.key]
  if (!turn) return
  event.preventDefault()
  const mood = days[selected]?.mood ?? 3
  if (shownUntil) stop()
  color(clamp(mood + turn, 0, 6))
}

const boardCanvas = $("board")
let dragging = false
function touch(event, choose) {
  const board = layout()
  const day = board.dayAt(yearOf(selected), event.offsetX - board.left, event.offsetY - board.top)
  if (day === finger && !choose) return
  finger = day
  wake()
  if (!dragging) return
  if (day <= today) select(day)
  else if (choose) flash("That day hasn't happened yet")
}
boardCanvas.onpointerdown = event => {
  if (event.button !== 0) return
  boardCanvas.setPointerCapture(event.pointerId)
  dragging = true
  touch(event, true)
}
boardCanvas.onpointermove = event => (dragging || event.pointerType === "mouse") && touch(event, false)
for (const name of ["pointerup", "pointercancel", "pointerleave"]) {
  boardCanvas.addEventListener(name, event => {
    dragging = false
    if (name === "pointerup" && event.pointerType === "mouse") return
    finger = null
    wake()
  })
}
boardCanvas.onkeydown = event => {
  const [along, across] = layout().sideways ? [31, 1] : [1, 31]
  const turn = { ArrowUp: -along, ArrowDown: along, ArrowLeft: -across, ArrowRight: across }[event.key]
  if (!turn) return
  event.preventDefault()
  const next = Math.abs(turn) === 1 ? add(selected, turn) : sameDate(selected, Math.sign(turn))
  if (next > today) flash("That day hasn't happened yet")
  else select(next)
}
function sameDate(day, months) {
  const month = yearOf(day) * 12 + monthOf(day) - 1 + months
  const [year, slot] = [Math.floor(month / 12), (month % 12) + 1]
  return make(year, slot, Math.min(dateOf(day), lengthOf(year, slot)))
}

function newDay() {
  const now = squishDay()
  if (now === today) return
  const follow = selected === today
  today = now
  if (follow) select(today)
  else render()
}
setInterval(newDay, 20_000)
document.addEventListener("visibilitychange", () => !document.hidden && newDay())
addEventListener("storage", event => {
  if (event.key !== KEY) return
  days = readDays() ?? {}
  render()
})
new ResizeObserver(wake).observe($("app"))
dark.addEventListener("change", render)
document.fonts.ready.then(wake)

try {
  days = readDays()
} catch {
  days = {}
  try {
    localStorage.setItem(`${KEY}.unreadable`, localStorage.getItem(KEY))
    tell("Squish couldn't read the days saved in this browser, so it started fresh.")
  } catch {
    tell("This browser is blocking storage, so nothing you do here will be saved.")
  }
}
if (days === null) await fill()
select(today)
showPhotos()
