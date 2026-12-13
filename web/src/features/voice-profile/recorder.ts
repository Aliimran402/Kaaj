import { useCallback, useEffect, useRef, useState } from 'react';

// The microphone, for the voice profile (M3-3): MediaRecorder keeps the sound (for the AI), and the browser's own
// speech recognition (Chrome, Edge) writes the words while the job seeker speaks, so the rules can read them even
// without an AI. Both stop at the time limit.

/** The browser's speech recognition, which TypeScript's DOM types don't include yet. */
type Recognition = {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((event: RecognitionEvent) => void) | null;
  onend: (() => void) | null;
  onerror: ((event: { error: string }) => void) | null;
  start(): void;
  stop(): void;
};
type RecognitionEvent = {
  resultIndex: number;
  results: ArrayLike<{ isFinal: boolean; 0: { transcript: string } }>;
};
type RecognitionConstructor = new () => Recognition;

function recognitionConstructor(): RecognitionConstructor | null {
  const w = window as unknown as { SpeechRecognition?: RecognitionConstructor; webkitSpeechRecognition?: RecognitionConstructor };
  return w.SpeechRecognition ?? w.webkitSpeechRecognition ?? null;
}

function canRecord(): boolean {
  return typeof MediaRecorder !== 'undefined' && Boolean(navigator.mediaDevices?.getUserMedia);
}

/** idle: ready; recording; done: a recording is there; denied: no microphone permission; unsupported: can't record. */
export type RecorderState = 'idle' | 'recording' | 'done' | 'denied' | 'unsupported';

export function useVoiceRecorder(language: 'bn' | 'en', maxSeconds: number) {
  const [state, setState] = useState<RecorderState>(() => (canRecord() ? 'idle' : 'unsupported'));
  const [seconds, setSeconds] = useState(0);
  const [words, setWords] = useState('');
  const [interim, setInterim] = useState('');
  const [audio, setAudio] = useState<Blob | null>(null);
  const recorder = useRef<MediaRecorder | null>(null);
  const recognition = useRef<Recognition | null>(null);
  const stream = useRef<MediaStream | null>(null);
  const timer = useRef<number | null>(null);
  const finalWords = useRef('');
  const active = useRef(false);
  const speechSupported = recognitionConstructor() != null;

  const stop = useCallback(() => {
    if (!active.current) return;
    active.current = false;
    if (timer.current != null) window.clearInterval(timer.current);
    timer.current = null;
    recognition.current?.stop();
    if (recorder.current?.state === 'recording') recorder.current.stop();
    setInterim('');
    setState('done');
  }, []);

  const start = useCallback(async () => {
    if (active.current) return;
    finalWords.current = '';
    setWords('');
    setInterim('');
    setAudio(null);
    setSeconds(0);
    let media: MediaStream;
    try {
      media = await navigator.mediaDevices.getUserMedia({ audio: true });
    } catch {
      setState('denied');
      return;
    }
    stream.current = media;
    const chunks: Blob[] = [];
    const mediaRecorder = new MediaRecorder(media);
    mediaRecorder.ondataavailable = (event) => {
      if (event.data.size > 0) chunks.push(event.data);
    };
    mediaRecorder.onstop = () => {
      setAudio(new Blob(chunks, { type: mediaRecorder.mimeType || 'audio/webm' }));
      media.getTracks().forEach((track) => track.stop());
    };
    recorder.current = mediaRecorder;
    mediaRecorder.start();
    active.current = true;

    const Speech = recognitionConstructor();
    if (Speech) {
      const speech = new Speech();
      speech.lang = language === 'en' ? 'en-US' : 'bn-BD';
      speech.continuous = true;
      speech.interimResults = true;
      speech.onresult = (event) => {
        let pending = '';
        for (let i = event.resultIndex; i < event.results.length; i++) {
          const result = event.results[i];
          if (result.isFinal) finalWords.current = `${finalWords.current} ${result[0].transcript}`.trim();
          else pending += result[0].transcript;
        }
        setWords(finalWords.current);
        setInterim(pending);
      };
      // Chrome stops listening after a pause: start again while the recording goes on
      speech.onend = () => {
        if (!active.current) return;
        try {
          speech.start();
        } catch {
          // already listening
        }
      };
      speech.onerror = () => {};
      recognition.current = speech;
      try {
        speech.start();
      } catch {
        recognition.current = null;
      }
    }

    const startedAt = Date.now();
    timer.current = window.setInterval(() => {
      const elapsed = Math.floor((Date.now() - startedAt) / 1000);
      setSeconds(Math.min(elapsed, maxSeconds));
      if (elapsed >= maxSeconds) stop();
    }, 250);
    setState('recording');
  }, [language, maxSeconds, stop]);

  const reset = useCallback(() => {
    stop();
    finalWords.current = '';
    setWords('');
    setInterim('');
    setAudio(null);
    setSeconds(0);
    setState(canRecord() ? 'idle' : 'unsupported');
  }, [stop]);

  // Leaving the page stops the microphone
  useEffect(
    () => () => {
      active.current = false;
      if (timer.current != null) window.clearInterval(timer.current);
      recognition.current?.stop();
      if (recorder.current?.state === 'recording') recorder.current.stop();
      stream.current?.getTracks().forEach((track) => track.stop());
    },
    [],
  );

  return {
    state,
    seconds,
    /** The words heard so far, with the words still being recognised at the end. */
    transcript: `${words} ${interim}`.trim(),
    audio,
    speechSupported,
    start,
    stop,
    reset,
  };
}
