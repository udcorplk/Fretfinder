// Runs the song analysis off the main thread so the screen stays smooth.
import { analyze } from "./listen-core.js";
self.onmessage = (e) => {
  const { pcm, sr } = e.data;
  const r = analyze(pcm, pcm.length, sr, (f) => self.postMessage({ progress: f }));
  self.postMessage({ result: r });
};
