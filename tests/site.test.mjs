import assert from "node:assert/strict"
import { readFileSync } from "node:fs"
import { test } from "node:test"
import { add, decodeDays, encodeDays, lengthOf, monthName, squishDay, weekdayName, weekdayOf } from "../docs/js/days.js"
import { letter, makeRecap, recapLines, script, spread, wordOfTheYear } from "../docs/js/recap.js"
import { sampleDays } from "../docs/js/sample.js"

const run = (from, ...days) => Object.fromEntries(days.map((day, i) => [add(from, i), typeof day === "number" ? { mood: day, note: "" } : { mood: day[0], note: day[1] }]))

test("a day ends at 4 AM", () => {
  assert.equal(squishDay(new Date(2027, 0, 1, 1, 30)), "2026-12-31")
  assert.equal(squishDay(new Date(2027, 0, 1, 4, 0)), "2027-01-01")
  assert.equal(squishDay(new Date(2028, 2, 1, 2, 0)), "2028-02-29")
})

test("dates and names line up", () => {
  assert.equal(lengthOf(2028, 2), 29)
  assert.equal(weekdayOf("2026-12-29"), 1)
  assert.equal(weekdayName(1), "Tuesday")
  assert.equal(monthName(12), "December")
})

test("backups round trip and broken ones are refused", () => {
  const days = run("2026-03-03", [0, 'it "ended"\nnew line'], 6)
  assert.deepEqual(decodeDays(encodeDays(days)), days)
  const bad = ["", "{}", '{"days":{}}', '{"app":"squish","version":1,"days":{"2026-01-01":{"mood":7}}}', '{"app":"squish","version":1,"days":{"2026-02-30":{"mood":1}}}', '{"app":"squish","version":1,"days":{"__proto__x":{"mood":1}}}']
  for (const text of bad) assert.throws(() => decodeDays(text), undefined, text)
  assert.equal(decodeDays(encodeDays(run("2026-01-01", [3, "a".repeat(900)])))["2026-01-01"].note.length, 280)
})

for (const one of JSON.parse(readFileSync(new URL("../app/src/test/resources/recaps.json", import.meta.url)))) {
  test(`the app and the site agree on ${one.name}`, () => {
    const days = [...one.moods].map((mood, i) => [add(one.from, i * one.every), mood]).filter(([, mood]) => mood !== "-")
    const recap = makeRecap(2026, Object.fromEntries(days.map(([day, mood]) => [day, { mood: Number(mood), note: one.notes[day] ?? "" }])))
    const names = { run: "days", undefined: "nothing" }
    const scenes = script(recap, new Set(one.photos)).map(({ show, color, face, title, lines, note = null, from = null, length = 0 }) =>
      [names[show] ?? show, color, face, title, lines, note, from, length])
    assert.deepEqual({ scenes, letter: letter(recap), lines: recapLines(recap) }, { scenes: one.scenes, letter: one.letter, lines: one.lines })
  })
}

test("a recap needs a week and quotes each note once", () => {
  assert.equal(makeRecap(2026, run("2026-01-01", 3, 3, 3, 3, 3, 3)), null)
  const days = run("2026-01-01", [5, "Snow on the roof"], [0, "We broke up"], 0, 1, 0, 1, 1, 1, 2, 5, 5, 6, 5, 5, [6, "Beach with Maya"], 5, [3, "Made soup"])
  const recap = makeRecap(2026, days)
  const scenes = script(recap)
  assert.equal(recap.title, "The comeback year")
  assert.ok(scenes.some(scene => scene.title === "Then came January 2."))
  assert.ok(scenes.some(scene => scene.show === "oneday" && scene.from === "2026-01-15"))
  assert.ok(letter(recap).join(" ").includes("\u201CBeach with Maya.\u201D"))
  const quoted = scenes.map(scene => scene.note).filter(Boolean)
  assert.equal(new Set(quoted).size, quoted.length)
})

test("hard years get gentle words", () => {
  const recap = makeRecap(2026, run("2026-01-01", ...Array.from({ length: 20 }, (_, i) => i % 2)))
  const words = JSON.stringify(script(recap)) + letter(recap)
  for (const loud of ["unstoppable", "My cheeks hurt", "how good you looked", "more times for this"]) assert.ok(!words.includes(loud), loud)
  assert.ok(words.includes("I'm proud of you"))
})

test("word of the year and photo spread", () => {
  assert.deepEqual(wordOfTheYear(Object.entries(run("2026-01-01", [4, "Really good practice"], [4, "PRACTICE again"], [4, "practice, practice"]))), ["practice", 3])
  assert.deepEqual(spread([1, 2, 3, 4, 5], 4), [1, 2, 3, 5])
})

test("the sample always gives a full recap, whatever the date", () => {
  for (const today of ["2026-12-30", "2027-01-01", "2027-01-05", "2027-03-20", "2028-03-01", "2027-07-15"]) {
    const { days } = sampleDays(today)
    assert.ok(Object.keys(days).every(day => day < today), today)
    assert.deepEqual(decodeDays(encodeDays(days)), Object.fromEntries(Object.entries(days).sort()))
    const year = Number(today.slice(0, 4))
    const recaps = [year, year - 1].map(one => makeRecap(one, days)).filter(Boolean)
    assert.ok(Math.max(...recaps.map(recap => script(recap).length)) >= 7, today)
  }
})
