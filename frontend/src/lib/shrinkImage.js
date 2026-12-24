// Crops the middle square and shrinks it to 128x128 JPEG, lowering quality until it is within 20 KB.
const MAX_BYTES = 20 * 1024

export default async function shrinkImage(file) {
  if (!file.type.startsWith('image/')) throw new Error('Choose an image file.')
  if (file.size > 5 * 1024 * 1024) throw new Error('Choose an image smaller than 5 MB.')
  const image = await createImageBitmap(file).catch(() => {
    throw new Error('That image could not be read.')
  })
  const side = Math.min(image.width, image.height)
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = 128
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = '#fff' // transparent areas would turn black in a JPEG
  ctx.fillRect(0, 0, 128, 128)
  ctx.drawImage(image, (image.width - side) / 2, (image.height - side) / 2, side, side, 0, 0, 128, 128)
  for (let quality = 0.85; quality > 0.2; quality -= 0.15) {
    const base64 = canvas.toDataURL('image/jpeg', quality).split(',')[1]
    if ((base64.length * 3) / 4 <= MAX_BYTES) return base64
  }
  throw new Error('That picture could not be made small enough. Try another one.')
}
