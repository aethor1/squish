import { MOODS, add, monthDay } from "./days.js"
import { board, day as dayskin, faceColor, fit, jelly, tile } from "./draw.js"
import { firstPhotos } from "./photos.js"
import { dayToKeep, letter, recapLines, script, spread } from "./recap.js"

const $ = id => document.getElementById(id)
const make = (tag, options = {}, ...children) => {
  const element = Object.assign(document.createElement(tag), options)
  element.append(...children)
  return element
}

function towers(values, moods, labels) {
  const most = Math.max(...values, 0.01)
  return {
    labels,
    paint(pen, width, height, grown) {
      const gap = 5
      const wide = (width - gap * (values.length - 1)) / values.length
      const tall = 15
      const top = Math.max(1, Math.min(14, Math.floor((height + gap) / (tall + gap))))
      values.forEach((value, i) => {
        const count = value <= 0 ? 0 : Math.max(1, Math.min(top, Math.round((value / most) * top * grown)))
        for (let level = 0; level < count; level++) {
          const y = height - tall - level * (tall + gap)
          tile(pen, i * (wide + gap) - 1.5, y - 1.5, wide + 3, tall + 3, null, dayskin)
          tile(pen, i * (wide + gap), y, wide, tall, moods[i], dayskin)
        }
      })
    },
  }
}

const run = (recap, from, length) => ({
  paint(pen, width, height, grown) {
    const gap = 6
    const wide = (width - gap * 6) / 7
    const rows = Math.ceil(length / 7)
    const tall = Math.min(30, (height - gap * (rows - 1)) / rows)
    for (let i = 0; i < Math.round(length * grown); i++) {
      const [x, y] = [(i % 7) * (wide + gap), Math.floor(i / 7) * (tall + gap)]
      tile(pen, x - 1.5, y - 1.5, wide + 3, tall + 3, null, dayskin)
      tile(pen, x, y, wide, tall, recap.days[add(from, i)]?.mood ?? null, dayskin)
    }
  },
})

const reveal = (recap, skin) => ({
  paint(pen, width, height, grown) {
    const shown = new Set(recap.entries.slice(0, Math.round(recap.entries.length * grown)).map(([day]) => day))
    board(pen, 2, 2, width - 4, height - 4, 3, recap.year, day => (shown.has(day) ? recap.days[day].mood : null), skin)
  },
})

export async function openStory(recap, { skin, calm, share }) {
  const found = await firstPhotos().catch(() => new Map())
  const good = recap.entries.filter(([day, { mood }]) => mood >= 4 && found.has(day)).map(([day]) => day)
  const scenes = script(recap, new Set(good))
  const urls = new Map(good.map(day => [day, URL.createObjectURL(found.get(day))]))
  const dialog = $("story")
  const host = { press: 0, speed: 0, mood: scenes[0].face, goal: scenes[0].face }
  let at = 0
  let art = null
  let born = 0
  let timers = []
  let running = true

  const collage = days => make("div", { className: `collage n${days.length}` }, ...days.map(day =>
    make("figure", {}, make("img", { src: urls.get(day), alt: `Photo from ${monthDay(day)}` }), make("figcaption", { textContent: monthDay(day) }))))

  const drawing = (painting, className = "") => {
    art = { ...painting, canvas: make("canvas", {}) }
    const labels = painting.labels && make("div", { className: "labels" }, ...painting.labels.map(textContent => make("span", { textContent })))
    return make("div", { className: `art ${className}` }, art.canvas, ...(labels ? [labels] : []))
  }

  const shows = {
    board: () => drawing(reveal(recap, skin)),
    moods: () => drawing(towers(recap.counts, MOODS.map((_, i) => i), recap.counts)),
    weekdays: () => drawing(towers(recap.weekdays.map(value => (value === null ? 0 : value + 1)), recap.weekdays.map(value => value && Math.round(value)), ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"])),
    run: scene => drawing(run(recap, scene.from, scene.length)),
    oneday: scene => (urls.has(scene.from) ? collage([scene.from]) : null),
    photos: () => collage(spread(good.filter(day => day !== dayToKeep(recap, new Set(good))), 4)),
    ending: () => {
      const button = make("button", { className: "solid", textContent: `Share your ${recap.year}`, onclick: event => {
        event.stopPropagation()
        share({ title: recap.title, lines: recapLines(recap) })
      } })
      return make("div", { className: "ending beat" }, button, drawing(reveal(recap, dayskin), "slab"))
    },
  }

  function render() {
    const scene = scenes[at]
    const { note } = scene
    timers.forEach(clearTimeout)
    art = null
    dialog.style.setProperty("--back", scene.color === null ? skin.mat : faceColor(scene.color, skin))
    dialog.style.setProperty("--ink", scene.color === null ? skin.text : "#2a1f4a")
    $("bars").replaceChildren(...scenes.map((_, i) => make("i", { className: i <= at ? "on" : "" })))
    const beats = [
      ...(note ? [make("blockquote", {}, make("small", { textContent: `${monthDay(note)}, ${MOODS[recap.days[note].mood]}` }), recap.days[note].note)] : []),
      ...scene.lines.map(textContent => make("p", { textContent })),
      ...(scene.show === "letter" ? letter(recap).map(textContent => make("p", { className: "letter", textContent })) : []),
    ]
    beats.forEach((beat, i) => {
      beat.classList.add("beat")
      const delay = calm ? 0 : 500 + i * (scene.show === "letter" ? 900 : 1200)
      beat.style.animationDelay = `${delay}ms`
      if (!calm) timers.push(setTimeout(() => { host.press = 0.4 }, delay))
    })
    const extra = shows[scene.show]?.(scene)
    $("scene").replaceChildren(make("h2", { textContent: scene.title, className: scene.title.length > 34 ? "long" : "" }), ...beats, ...(extra ? [extra] : []))
    $("scene").scrollTop = 0
    $("story-back").disabled = at === 0
    $("story-next").textContent = at === scenes.length - 1 ? "Done" : "Next"
    host.goal = scene.face
    if (!calm) host.press = 1
    born = performance.now()
  }

  function go(turn) {
    if (at + turn < 0) return
    if (at + turn >= scenes.length) return dialog.close()
    at += turn
    navigator.vibrate?.(6)
    render()
  }

  let last = performance.now()
  function frame(now) {
    if (!running) return
    const dt = Math.min(0.032, (now - last) / 1000)
    last = now
    host.speed += (-host.press * 340 - host.speed * 9) * dt
    host.press += host.speed * dt
    host.mood += (host.goal - host.mood) * Math.min(1, dt * 8)
    const { pen, width, height } = fit($("host"))
    const plain = scenes[at].color === null
    jelly(pen, width, height, { press: host.press, color: plain ? recap.topMood : null, mood: host.mood, skin: plain ? skin : dayskin })
    if (art && art.grown !== 1) {
      const canvas = fit(art.canvas)
      art.grown = calm ? 1 : Math.min(1, (now - born) / 1500)
      art.paint(canvas.pen, canvas.width, canvas.height, art.grown)
    }
    requestAnimationFrame(frame)
  }

  const events = new AbortController()
  const on = (target, name, action) => target.addEventListener(name, action, { signal: events.signal })
  on($("story-close"), "click", () => dialog.close())
  on($("story-back"), "click", () => go(-1))
  on($("story-next"), "click", () => go(1))
  on($("scene"), "click", event => go(event.clientX < innerWidth * 0.3 ? -1 : 1))
  on($("host"), "click", () => go(1))
  on(window, "resize", () => { if (art) art.grown = 0 })
  on(dialog, "keydown", event => {
    if (event.key === "ArrowRight") go(1)
    if (event.key === "ArrowLeft") go(-1)
  })
  on(dialog, "close", () => {
    running = false
    timers.forEach(clearTimeout)
    urls.forEach(url => URL.revokeObjectURL(url))
    $("scene").replaceChildren()
    events.abort()
  })
  dialog.showModal()
  $("story-next").focus()
  render()
  requestAnimationFrame(frame)
}
