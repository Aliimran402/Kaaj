import { createWorker, OEM } from 'tesseract.js';

function resized(canvas: HTMLCanvasElement, scale: number) {
  const copy = document.createElement('canvas');
  copy.width = Math.max(1, Math.round(canvas.width * scale));
  copy.height = Math.max(1, Math.round(canvas.height * scale));
  copy.getContext('2d')!.drawImage(canvas, 0, 0, copy.width, copy.height);
  return copy;
}

const normalized = (text: string) => text.normalize('NFC').replace(/\s+/gu, ' ').trim();
const withoutAmounts = (text: string) => normalized(text).replace(/[A-Za-z0-9০-৯,]+ *(?=টাকা)/gu, '');

// Same-origin, lazy-loaded assets. Neither the original screenshot nor the masked pixels leave the browser.
export async function readScreenshot(canvas: HTMLCanvasElement, signal: AbortSignal) {
  signal.throwIfAborted();
  const worker = await createWorker('ben+eng', OEM.LSTM_ONLY, {
    workerPath: '/ocr/worker.min.js', corePath: '/ocr/tesseract-core-lstm.wasm.js',
    langPath: '/ocr', workerBlobURL: false, cacheMethod: 'none',
    errorHandler: () => {}, // Surface errors in the page, without logging the image or its text.
  });
  const stop = () => { void worker.terminate(); };
  signal.addEventListener('abort', stop, { once: true });
  try {
    signal.throwIfAborted();
    let { data } = await worker.recognize(canvas);
    // A bilingual pass can confuse Bangla digits with Latin characters. A page-wide confidence
    // score is unreliable for individual amounts. Require two agreeing transcripts from the masked image.
    let verifyAmount = false;
    if (/[A-Za-z0-9][A-Za-z0-9,]*\s*টাকা/u.test(data.text) && !signal.aborted) {
      await worker.reinitialize('ben', OEM.LSTM_ONLY);
      signal.throwIfAborted();
      const retry = (await worker.recognize(resized(canvas, 0.75))).data;
      verifyAmount = normalized(data.text) !== normalized(retry.text);
      if (verifyAmount && retry.confidence >= 80 && /[০-৯]\s*টাকা/u.test(retry.text)
        && withoutAmounts(retry.text) === withoutAmounts(data.text)) {
        signal.throwIfAborted();
        const confirm = (await worker.recognize(resized(canvas, 0.5))).data;
        if (confirm.confidence >= 80 && normalized(confirm.text) === normalized(retry.text)) data = retry;
      }
    }
    const text = data.text.trim();
    if (data.confidence < 25 || !/\p{L}/u.test(text)) throw new Error('Unreadable');
    return { text, verifyAmount };
  } finally {
    signal.removeEventListener('abort', stop);
    stop();
  }
}
