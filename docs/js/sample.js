import { add, between, make, yearOf } from "./days.js"

const notes = {
  "01-01": [4, "Got soaked. Laughed the whole way home."],
  "02-14": [5, "Made pancakes at midnight with Maya"],
  "03-03": [0, "She said we should talk."],
  "03-11": [1, "Couldn't get out of bed until noon"],
  "04-13": [4, "Laughed at practice for the first time in weeks"],
  "05-20": [5, "Robotics practice ran late, worth it"],
  "06-20": [6, "Hiked to the ridge with Maya and Sam"],
  "07-03": [6, "Beach with Maya. Sunburned and happy"],
  "08-09": [3, "Made soup. Watched the rain"],
  "09-02": [3, "First day back. Nervous but fine"],
  "10-11": [6, "Best friend's wedding. Danced until my feet gave up."],
  "11-14": [5, "Practice, then tacos with Sam"],
  "12-21": [6, "Snow day. Built a fort with my cousins."],
}
const pictures = { "06-20": "ridge", "07-03": "beach", "10-11": "wedding", "12-21": "snow" }

export function sampleDays(today) {
  const year = yearOf(today)
  const placed = month => (`${year}-${month}` < today ? `${year}-${month}` : `${year - 1}-${month}`)
  const hardFrom = placed("03-03")
  let seed = 11
  const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647
  let drift = 4
  const days = {}
  for (let day = make(year - 1, 1, 1); day < today; day = add(day, 1)) {
    const into = between(hardFrom, day)
    drift = into >= 0 && into < 40 ? 0.4 + (into / 40) * 3.2 : drift + (random() - 0.5) * 2.2 + (4.7 - drift) * 0.2
    days[day] = { mood: Math.max(0, Math.min(6, Math.round(drift + (random() - 0.5) * 0.8))), note: "" }
  }
  for (const [month, [mood, note]] of Object.entries(notes)) if (days[placed(month)]) days[placed(month)] = { mood, note }
  const photos = Object.entries(pictures).map(([month, name]) => ({ day: placed(month), name })).filter(({ day }) => days[day])
  return { days, photos }
}
