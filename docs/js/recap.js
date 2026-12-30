import { MOODS, add, between, monthDay, monthName, monthOf, weekdayName, weekdayOf, yearOf } from "./days.js"

export const RECAP_NEEDS = 7
const GOOD = 4

const average = numbers => numbers.reduce((sum, number) => sum + number, 0) / numbers.length
const pick = (items, better) => items.reduce((best, item) => (best === undefined || better(item, best) ? item : best), undefined)
const times = count => (count === 1 ? "once" : `${count} times`)
const dayCount = count => (count === 1 ? "1 day" : `${count} days`)

function longestStreak(entries) {
  let best = null
  let start = null
  let last = null
  for (const [day, { mood }] of entries) {
    if (mood < GOOD) {
      start = null
      continue
    }
    if (!start || add(last, 1) !== day) start = day
    last = day
    const length = between(start, day) + 1
    if (length > (best?.length ?? 1)) best = { from: start, to: day, length }
  }
  return best
}

function findComeback(entries) {
  const weeks = entries.slice(6).map((_, i) => entries.slice(i, i + 7)).filter(week => between(week[0][0], week[6][0]) < 10)
  const mean = week => average(week.map(([, { mood }]) => mood))
  const low = pick(weeks, (a, b) => mean(a) < mean(b))
  if (!low || mean(low) > 2.2) return null
  const back = weeks.find(week => week[0][0] > low[6][0] && mean(week) >= GOOD)
  return back ? { from: low[0][0], to: back[0][0], length: between(low[0][0], back[0][0]) } : null
}

export function makeRecap(year, all) {
  const entries = Object.keys(all).filter(day => yearOf(day) === year).sort().map(day => [day, all[day]])
  if (entries.length < RECAP_NEEDS) return null
  const moods = entries.map(([, { mood }]) => mood)
  const counts = MOODS.map((_, mood) => moods.filter(one => one === mood).length)
  const topMood = counts.lastIndexOf(Math.max(...counts))
  const averages = (size, slotOf, least) =>
    Array.from({ length: size }, (_, slot) => {
      const mine = entries.filter(([day]) => slotOf(day) === slot).map(([, { mood }]) => mood)
      return mine.length >= least ? average(mine) : null
    })
  const months = averages(12, day => monthOf(day) - 1, 3)
  const weekdays = averages(7, weekdayOf, 2)
  const ranked = months.map((value, i) => ({ value, month: i + 1 })).filter(({ value }) => value !== null).sort((a, b) => a.value - b.value)
  const streak = longestStreak(entries)
  const comeback = findComeback(entries)
  return {
    year,
    entries,
    days: Object.fromEntries(entries),
    counts,
    topMood,
    topMoodDays: counts[topMood],
    average: average(moods),
    streak,
    comeback,
    months,
    weekdays,
    bestMonth: ranked.length > 1 ? ranked.at(-1).month : null,
    lightMonth: ranked.length > 1 && ranked.at(-1).value >= GOOD ? ranked.at(-1).month : null,
    title: comeback ? "The comeback year"
      : streak?.length >= 14 ? "The good streak year"
        : Math.max(...moods) - Math.min(...moods) <= 2 ? "The steady year"
          : average(moods) >= 4.5 ? "The bright year" : "The colorful year",
  }
}

const tinyWords = new Set((
  "about after again also always another around back been before being best came come could days didn does doing done down even ever every " +
  "felt finally first from gave getting give goes going gone good great have having here into just kind know last later like little long " +
  "made make many more morning most much need never next nice night nothing okay only other over people pretty really same says some " +
  "something still stuff such than that their them then there these they thing things think this time today told took tomorrow tonight " +
  "very want wanted week well went were what when where which while will with without woke work would year yesterday your bad day " +
  "feel feeling because until whole again though through they're it's didn't wasn't couldn't don't"
).split(" "))

export function wordOfTheYear(entries) {
  const counts = new Map()
  for (const [, { note }] of entries) {
    const words = (note.toLowerCase().match(/[\p{L}']+/gu) ?? []).map(word => word.replace(/^'+|'+$/g, ""))
    for (const word of new Set(words)) if (word.length >= 4 && !tinyWords.has(word)) counts.set(word, (counts.get(word) ?? 0) + 1)
  }
  return pick([...counts].filter(([, count]) => count >= 3), (a, b) => (a[1] - b[1] || a[0].length - b[0].length) > 0) ?? null
}

export function dayToKeep(recap, photographed = new Set()) {
  const rank = ([day, { mood, note }]) => [Boolean(note.trim()), photographed.has(day), mood, note.length].map(Number)
  const better = (a, b) => {
    const [x, y] = [rank(a), rank(b)]
    const i = x.findIndex((value, slot) => value !== y[slot])
    return i >= 0 && x[i] > y[i]
  }
  return pick(recap.entries.filter(([day, { mood, note }]) => mood >= 5 && (note.trim() || photographed.has(day))), better)?.[0] ?? null
}

export const spread = (items, count) =>
  items.length <= count ? items : Array.from({ length: count }, (_, i) => items[Math.floor((i * (items.length - 1)) / (count - 1))])

const moodLines = [
  ["This year was heavy.", count => `You told me Awful ${times(count)}. Thank you for telling me at all.`],
  ["So much of it was uphill.", count => `${dayCount(count)} were Rough, and you got through every one.`],
  ["A lot of days were just days.", count => `You told me Meh ${times(count)}. Those count too.`],
  ["You kept it steady.", count => `Okay, ${times(count)}. There's something brave about an ordinary day.`],
  ["Mostly? You were good.", count => `${dayCount(count)} of plain, honest Good. That's rarer than people think.`],
  ["You know what I heard most? Great.", count => `You slid me there ${times(count)}. I started leaning that way on my own.`],
  ["You had an amazing year. I was there.", count => `You pushed me all the way to the end ${times(count)}. My cheeks hurt.`],
]

const streakLine = length =>
  length >= 60 ? "That's a whole season of good."
    : length >= 28 ? "That's a month of good, back to back."
      : length >= 14 ? "Two weeks and more without a bad one."
        : length >= 7 ? "A full week where nothing knocked you over." : "Small, but I was cheering the whole time."

export function script(recap, photographed = new Set()) {
  const { days, entries, comeback, streak, topMood, topMoodDays, weekdays } = recap
  const scenes = []
  const said = day => Boolean(days[day]?.note.trim())
  const used = new Set()
  const heavy = recap.average < 2.5
  const [first, opening] = entries[0]
  const noted = entries.filter(([day]) => said(day))

  scenes.push({
    show: "board", color: null, face: heavy ? 4 : 5, title: "Hey. Sit with me a minute.",
    lines: [`You came to see me ${times(entries.length)} in ${recap.year}.`, "I kept every single one."],
  })
  const keep = dayToKeep(recap, photographed)
  if (said(first) && first !== keep) {
    used.add(first)
    scenes.push({
      color: opening.mood, face: opening.mood, title: "The first thing you told me this year.", note: first,
      lines: [opening.mood >= 4 ? "What a way to walk in." : "Not the easiest start. You wrote it down anyway."],
    })
  }
  const [moodTitle, moodLine] = moodLines[topMood]
  scenes.push({ show: "moods", color: topMood, face: topMood <= 1 ? 3 : topMood, title: moodTitle, lines: [moodLine(topMoodDays)] })

  if (comeback) {
    const stretch = entries.filter(([day]) => day >= comeback.from && day < comeback.to)
    const hard = stretch.filter(([, { mood }]) => mood <= 2).length
    const rank = ([day, { mood }]) => (day === comeback.from ? -1 : mood)
    const quote = pick(stretch.filter(([day, { mood }]) => said(day) && !used.has(day) && mood <= 2), (a, b) => rank(a) < rank(b))?.[0]
    if (quote) used.add(quote)
    scenes.push({
      color: 1, face: 1, title: `Then came ${monthDay(comeback.from)}.`, note: quote,
      lines: [
        `The days after it were heavy. ${hard} of the next ${comeback.length} days were hard ones.`,
        `You still came back and told me the truth, ${times(stretch.length)}.`,
      ],
    }, {
      show: "run", color: 3, face: 5, title: `And then, ${monthDay(comeback.to)}.`, from: comeback.from, length: comeback.length + 7,
      lines: [`Your first good week in ${comeback.length} days.`, "You might not have noticed it turning. I did."],
    })
  } else {
    const low = pick(noted.filter(([day, { mood }]) => mood <= 1 && !used.has(day)), (a, b) => a[1].mood < b[1].mood)?.[0]
    if (low) {
      used.add(low)
      scenes.push({ color: 1, face: 2, title: "I remember this one.", note: low, lines: ["You didn't have to tell me. I'm glad you did."] })
    }
  }

  if (streak?.length >= 3) {
    scenes.push({
      show: "run", color: 6, face: 6, title: streak.length >= 14 ? "You were unstoppable." : "Look at you go.", from: streak.from, length: streak.length,
      lines: [`${streak.length} good days in a row, ${monthDay(streak.from)} to ${monthDay(streak.to)}.`, streakLine(streak.length)],
    })
  }

  const ranked = weekdays.map((value, weekday) => ({ value, weekday })).filter(({ value }) => value !== null)
  const best = pick(ranked, (a, b) => a.value > b.value)
  const worst = pick(ranked, (a, b) => a.value < b.value)
  if (best && best.value >= GOOD && best.value - worst.value >= 0.6) {
    scenes.push({
      show: "weekdays", color: 5, face: 5, title: `Can we talk about you and ${weekdayName(best.weekday)}s?`,
      lines: ["You light up. Every other day is competing for second.", `${weekdayName(worst.weekday)}s came last. We don't have to discuss it.`],
    })
  }

  const word = wordOfTheYear(entries)
  if (word) {
    scenes.push({
      color: 4, face: 5, title: `\u201C${word[0][0].toUpperCase()}${word[0].slice(1)}.\u201D`,
      lines: [`That word showed up on ${word[1]} different days.`, "It must matter to you."],
    })
  }

  const small = pick(noted.filter(([day, { mood }]) => !used.has(day) && mood >= 2 && mood <= 4), (a, b) => a[1].note.length > b[1].note.length)?.[0]
  if (small) {
    scenes.push({
      color: days[small].mood, face: 4, title: "Not every day was big.", note: small,
      lines: ["I liked the small ones too. This one stuck with me."],
    })
  }

  if (keep) {
    scenes.push({
      show: "oneday", color: 6, face: 6, title: `If I could keep one day, it'd be ${monthDay(keep)}.`, note: said(keep) ? keep : undefined, from: keep,
      lines: [said(keep) ? "Read it again. That happened. To you." : "Look at it. You were really there."],
    })
  }
  if ([...photographed].some(day => day !== keep)) {
    scenes.push({ show: "photos", color: 3, face: 6, title: "I went through your good days.", lines: ["I couldn't pick, so here."] })
  }
  scenes.push({ show: "letter", color: null, face: 5, title: "I wrote you something.", lines: [] })
  scenes.push({
    show: "ending", color: Math.max(topMood, 3), face: heavy ? 4 : 6, title: `${recap.title}.`,
    lines: [heavy ? "You made it here. I'm proud of you. See you tomorrow night?" : `I'd get squished ${entries.length} more times for this. See you tomorrow night?`],
  })
  return scenes
}

export function letter(recap) {
  const { days, comeback, topMood, lightMonth } = recap
  const keep = dayToKeep(recap)
  const note = keep && days[keep].note.trim()
  return [
    "Dear you,",
    comeback ? `Around ${monthDay(comeback.from)} I wasn't sure what to say, so I just stayed. Then one evening you slid me toward the good side again, and I knew you were going to be okay.`
      : topMood <= 1 ? "This wasn't a gentle year. You carried a lot of it quietly, and then you came here and said it out loud. That takes more than people know."
        : topMood <= 3 ? `This was a year of ordinary days, and you showed up for ${recap.entries.length} of them. Most of a life is made of days like that. You took care of yours.`
          : "I hope you know how good you looked this year. Not every day. But so many of them that I lost count, and counting is my whole job.",
    note && `When next year gets loud, come back to ${monthDay(keep)}. \u201C${note}${/[\p{L}\p{N}]$/u.test(note) ? "." : ""}\u201D You get to keep that forever.`,
    lightMonth && `And remember ${monthName(lightMonth)}. You were so light in ${monthName(lightMonth)}.`,
    "There's a blank tile waiting for tomorrow. I can't wait to see what color it is.",
    "Love,",
    "Squish",
  ].filter(Boolean)
}

export const recapLines = recap => [
  `${recap.entries.length} days, mostly ${MOODS[recap.topMood]}`,
  recap.streak && `${recap.streak.length} good days in a row`,
  recap.bestMonth && `Best month: ${monthName(recap.bestMonth)}`,
].filter(Boolean)
