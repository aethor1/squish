const SAVED_SIZE = 1600

const done = request => new Promise((resolve, reject) => {
  request.onsuccess = () => resolve(request.result)
  request.onerror = () => reject(request.error)
})

let opened
function open() {
  opened ??= (() => {
    const request = indexedDB.open("squish", 1)
    request.onupgradeneeded = () => request.result.createObjectStore("photos", { keyPath: "id", autoIncrement: true }).createIndex("day", "day")
    return done(request)
  })()
  return opened
}
const photos = async mode => (await open()).transaction("photos", mode).objectStore("photos")

export const photosOn = async day => done((await photos("readonly")).index("day").getAll(day))
export const removePhoto = async id => done((await photos("readwrite")).delete(id))
export const clearPhotos = async () => done((await photos("readwrite")).clear())
export const savePhoto = async (day, blob) => done((await photos("readwrite")).add({ day, blob }))

export async function firstPhotos() {
  const first = new Map()
  for (const photo of await done((await photos("readonly")).getAll())) if (!first.has(photo.day)) first.set(photo.day, photo.blob)
  return first
}

export async function attachFile(day, file) {
  const image = await createImageBitmap(file)
  const scale = Math.min(1, SAVED_SIZE / Math.max(image.width, image.height))
  const canvas = Object.assign(document.createElement("canvas"), { width: Math.round(image.width * scale), height: Math.round(image.height * scale) })
  canvas.getContext("2d").drawImage(image, 0, 0, canvas.width, canvas.height)
  const blob = await new Promise(resolve => canvas.toBlob(resolve, "image/jpeg", 0.88))
  if (!blob) throw new Error("Unreadable picture")
  await savePhoto(day, blob)
}
