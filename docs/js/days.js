export const MOODS = ["Awful", "Rough", "Meh", "Okay", "Good", "Great", "Amazing"]
export const NOTE_LIMIT = 280
export const FIRST_YEAR = 2000
const DAY = 86_400_000

const at = day => new Date(`${day}T00:00:00Z`)
const show = (day, options) => at(day).toLocaleDateString("en-US", { ...options, timeZone: "UTC" })

export const make = (year, month, date) => `${year}-${String(month).padStart(2, "0")}-${String(date).padStart(2, "0")}`
export const add = (day, count) => new Date(at(day).getTime() + count * DAY).toISOString().slice(0, 10)
export const between = (from, to) => Math.round((at(to) - at(from)) / DAY)
export const lengthOf = (year, month) => new Date(Date.UTC(year, month, 0)).getUTCDate()
export const yearOf = day => Number(day.slice(0, 4))
export const monthOf = day => Number(day.slice(5, 7))
export const dateOf = day => Number(day.slice(8, 10))
export const weekdayOf = day => (at(day).getUTCDay() + 6) % 7
export const longDate = day => show(day, { weekday: "long", month: "long", day: "numeric" })
export const monthDay = day => show(day, { month: "long", day: "numeric" })
export const monthName = month => show(make(2024, month, 1), { month: "long" })
export const weekdayName = weekday => show(make(2024, 1, weekday + 1), { weekday: "long" })

export function squishDay(now = new Date()) {
  const shifted = new Date(now.getFullYear(), now.getMonth(), now.getDate(), now.getHours() - 4, now.getMinutes())
  return make(shifted.getFullYear(), shifted.getMonth() + 1, shifted.getDate())
}

export function encodeDays(days) {
  const sorted = Object.fromEntries(Object.keys(days).sort().map(day => [day, days[day]]))
  return JSON.stringify({ app: "squish", version: 1, days: sorted })
}

export function decodeDays(text) {
  const backup = JSON.parse(text)
  if (backup?.app !== "squish" || backup.version !== 1) throw new Error("Not a Squish backup")
  const days = {}
  for (const [day, { mood, note = "" }] of Object.entries(backup.days ?? {})) {
    const real = /^\d{4}-\d{2}-\d{2}$/.test(day) && add(day, 0) === day
    if (!real || !Number.isInteger(mood) || !MOODS[mood] || typeof note !== "string") throw new Error(`Bad day ${day}`)
    days[day] = { mood, note: note.slice(0, NOTE_LIMIT) }
  }
  return days
}
