import { ImagePlus, ScanText, Undo2, X } from 'lucide-react';
import { useEffect, useRef, useState, type PointerEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Button } from '../../components/ui';

type Point = { x: number; y: number };
type Cover = { start: Point; end: Point };

function draw(canvas: HTMLCanvasElement, image: HTMLImageElement, covers: Cover[]) {
  const ctx = canvas.getContext('2d')!;
  ctx.fillStyle = '#fff';
  ctx.fillRect(0, 0, canvas.width, canvas.height);
  ctx.drawImage(image, 0, 0, canvas.width, canvas.height);
  ctx.fillStyle = '#172337';
  for (const { start, end } of covers) ctx.fillRect(start.x, start.y, end.x - start.x, end.y - start.y);
}

export function Screenshot({ onRead }: { onRead: (text: string, preview: Blob, verifyAmount: boolean) => void }) {
  const { t } = useTranslation();
  const input = useRef<HTMLInputElement>(null);
  const canvas = useRef<HTMLCanvasElement>(null);
  const start = useRef<Point | null>(null);
  const [covers, setCovers] = useState<Cover[]>([]);
  const [image, setImage] = useState<HTMLImageElement>();
  const [error, setError] = useState<'invalid' | 'unreadable'>();
  const [busy, setBusy] = useState(false);
  const task = useRef<AbortController | null>(null);

  useEffect(() => () => task.current?.abort(), []);
  useEffect(() => {
    if (!image || !canvas.current) return;
    const scale = Math.min(2, 2400 / Math.max(image.naturalWidth, image.naturalHeight));
    canvas.current.width = Math.round(image.naturalWidth * scale);
    canvas.current.height = Math.round(image.naturalHeight * scale);
    draw(canvas.current, image, covers);
  }, [image, covers]);

  async function choose(file: File) {
    setError(undefined);
    if (!['image/png', 'image/jpeg'].includes(file.type) || file.size > 4 * 1024 * 1024) {
      setError('invalid');
      return;
    }
    setBusy(true);
    const url = URL.createObjectURL(file);
    try {
      const picture = new Image();
      picture.src = url;
      await picture.decode();
      if (picture.naturalWidth * picture.naturalHeight > 16000000) throw new Error('Oversized image');
      setImage(picture);
    } catch {
      setError('invalid');
    } finally {
      URL.revokeObjectURL(url);
      setBusy(false);
    }
  }

  function clear() {
    task.current?.abort();
    setImage(undefined);
    setCovers([]);
    setError(undefined);
    setBusy(false);
    start.current = null;
  }

  function point(event: PointerEvent<HTMLCanvasElement>) {
    const node = event.currentTarget;
    const box = node.getBoundingClientRect();
    return {
      x: Math.round((event.clientX - box.left) * node.width / box.width),
      y: Math.round((event.clientY - box.top) * node.height / box.height),
    };
  }

  async function read() {
    if (!image || !canvas.current || busy) return;
    const node = canvas.current;
    const controller = new AbortController();
    task.current = controller;
    const timeout = window.setTimeout(() => {
      controller.abort();
      setBusy(false);
      setError('unreadable');
    }, 60000);
    controller.signal.addEventListener('abort', () => window.clearTimeout(timeout), { once: true });
    setBusy(true);
    setError(undefined);
    try {
      const { readScreenshot } = await import('./ocr');
      const result = await readScreenshot(node, controller.signal);
      if (controller.signal.aborted) return;
      // The covered canvas has no source metadata or recoverable pixels under the covers.
      const preview = await new Promise<Blob | null>(resolve => node.toBlob(resolve));
      if (!preview) throw new Error('Preview unavailable');
      if (!controller.signal.aborted) onRead(result.text, preview, result.verifyAmount);
    } catch {
      if (!controller.signal.aborted) setError('unreadable');
    } finally {
      window.clearTimeout(timeout);
      if (!controller.signal.aborted) setBusy(false);
    }
  }

  return (
    <div className="space-y-4">
      <p className="text-sm text-muted">{t('offer.imageHint')}</p>
      {!image ? (
        <div className="flex flex-col items-center gap-3 rounded-control border border-dashed border-line-strong bg-page px-3 py-8">
          <input ref={input} type="file" accept="image/jpeg,image/png" hidden aria-label={t('offer.choose')}
            onChange={(e) => {
              const file = e.currentTarget.files?.[0];
              e.currentTarget.value = '';
              if (file) void choose(file);
            }} />
          <Button variant="secondary" loading={busy} onClick={() => input.current?.click()}>
            <ImagePlus aria-hidden className="size-5" />{t('offer.choose')}
          </Button>
          <span className="text-sm text-muted">{t('offer.types')}</span>
        </div>
      ) : (
        <>
          <p className="text-sm font-semibold">{t('offer.mask')}</p>
          <canvas ref={canvas} aria-label={t('offer.preview')}
            className="mx-auto max-h-[45vh] max-w-full cursor-crosshair touch-none border border-line"
            onPointerDown={(e) => {
              if (busy || !e.isPrimary) return;
              e.currentTarget.setPointerCapture(e.pointerId);
              start.current = point(e);
            }}
            onPointerMove={(e) => {
              if (start.current && e.isPrimary) draw(e.currentTarget, image, [...covers, { start: start.current, end: point(e) }]);
            }}
            onPointerUp={(e) => {
              if (!start.current || !e.isPrimary) return;
              const end = point(e);
              setCovers([...covers, { start: start.current, end }]);
              start.current = null;
            }}
            onPointerCancel={(e) => { start.current = null; draw(e.currentTarget, image, covers); }} />
          <div className="flex flex-wrap gap-2">
            <Button onClick={() => void read()} loading={busy}>
              {!busy && <ScanText aria-hidden className="size-5" />}{busy ? t('offer.reading') : t('offer.read')}
            </Button>
            <Button variant="ghost" disabled={!covers.length || busy} onClick={() => setCovers(covers.slice(0, -1))}>
              <Undo2 aria-hidden className="size-4" />{t('offer.undo')}
            </Button>
            <Button variant="ghost" onClick={clear}><X aria-hidden className="size-4" />{t('offer.remove')}</Button>
          </div>
        </>
      )}
      {error && <Alert tone="error">{t(`offer.${error}`)}</Alert>}
    </div>
  );
}
