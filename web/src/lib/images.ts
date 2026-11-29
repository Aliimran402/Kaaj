// Phone cameras take 3–8 MB photos; a profile photo needs far less. Shrinking it in the browser keeps it under the
// server's 3 MB limit and saves the job seeker's mobile data. The server re-encodes it again anyway.

const MAX_SIDE = 1024;
const QUALITY = 0.85;

/**
 * The photo as a JPEG at most 1024 px on its longest side, or the original file when the browser can't decode it
 * (then the type and size checks decide). Phone photos come out the right way up: createImageBitmap applies the
 * camera's orientation.
 */
export async function shrinkPhoto(file: File): Promise<File> {
  if (typeof createImageBitmap !== 'function') return file;
  let bitmap: ImageBitmap;
  try {
    bitmap = await createImageBitmap(file);
  } catch {
    return file; // not an image this browser can read
  }
  try {
    const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(bitmap.width * scale);
    canvas.height = Math.round(bitmap.height * scale);
    const context = canvas.getContext('2d');
    if (!context) return file;
    context.fillStyle = '#ffffff'; // a transparent PNG gets a white background in the JPEG
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', QUALITY));
    if (!blob || blob.size >= file.size) return file;
    const name = file.name.replace(/\.[^.]*$/, '') || 'photo';
    return new File([blob], `${name}.jpg`, { type: 'image/jpeg' });
  } catch {
    return file;
  } finally {
    bitmap.close();
  }
}
