import { beforeEach, expect, it, vi } from 'vitest';
import { readScreenshot } from './ocr';

const worker = vi.hoisted(() => ({
  recognize: vi.fn(),
  reinitialize: vi.fn(),
  terminate: vi.fn(),
}));
vi.mock('tesseract.js', () => ({ createWorker: async () => worker, OEM: { LSTM_ONLY: 1 } }));

beforeEach(() => {
  vi.resetAllMocks();
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({ drawImage: vi.fn() } as unknown as CanvasRenderingContext2D);
});

function read() {
  return readScreenshot(document.createElement('canvas'), new AbortController().signal);
}

it('checks a suspect amount at two sizes and prompts for human review even after agreement', async () => {
  worker.recognize.mockResolvedValueOnce({ data: { text: 'খরচ boo টাকা', confidence: 62 } })
    .mockResolvedValueOnce({ data: { text: 'খরচ ৮০০ টাকা', confidence: 92 } })
    .mockResolvedValueOnce({ data: { text: 'খরচ ৮০০ টাকা', confidence: 93 } });
  expect(await read()).toEqual({ text: 'খরচ ৮০০ টাকা', verifyAmount: true });
  expect(worker.reinitialize).toHaveBeenCalledWith('ben', 1);
  expect(worker.recognize.mock.calls.map(([canvas]) => canvas.width)).toEqual([300, 225, 150]);
  expect(worker.terminate).toHaveBeenCalledOnce();
});

it('keeps the bilingual text if the second reading is less confident', async () => {
  worker.recognize.mockResolvedValueOnce({ data: { text: 'বেতন 12000 টাকা', confidence: 89 } })
    .mockResolvedValueOnce({ data: { text: 'বেতন ১০০০ টাকা', confidence: 41 } });
  expect(await read()).toEqual({ text: 'বেতন 12000 টাকা', verifyAmount: true });
});

it('leaves the original reading for review when the two retries disagree', async () => {
  worker.recognize.mockResolvedValueOnce({ data: { text: 'খরচ 800 টাকা', confidence: 94 } })
    .mockResolvedValueOnce({ data: { text: 'খরচ ৪০০ টাকা', confidence: 92 } })
    .mockResolvedValueOnce({ data: { text: 'খরচ ৮০০ টাকা', confidence: 92 } });
  expect(await read()).toEqual({ text: 'খরচ 800 টাকা', verifyAmount: true });
});

it('does not substitute guessed text for an unreadable image', async () => {
  worker.recognize.mockResolvedValueOnce({ data: { text: '10', confidence: 14 } });
  await expect(read()).rejects.toThrow('Unreadable');
  expect(worker.reinitialize).not.toHaveBeenCalled();
  expect(worker.terminate).toHaveBeenCalledOnce();
});
