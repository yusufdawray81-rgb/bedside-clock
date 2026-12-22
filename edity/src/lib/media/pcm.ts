// Pure audio maths: no browser APIs, so all of it is unit tested.

export const RATE = 16_000;

/**
 * Turns decoded audio of any sample rate into one continuous 16 kHz mono stream whose
 * sample index always equals time since the start of the clip. Late starts and gaps
 * are filled with silence, audio before 0 is dropped, so word timings never drift.
 */
export class MonoResampler {
  private acc = 0;
  private accCount = 0;
  private srcPos = 0; // position inside the current output sample, in input samples
  private last = 0;
  /** Output samples produced so far. */
  produced = 0;

  push(input: Float32Array, inRate: number, timestamp: number): Float32Array {
    let skip = 0;
    if (timestamp < 0) skip = Math.min(input.length, Math.round(-timestamp * inRate));
    const expected = Math.round(Math.max(0, timestamp) * RATE);
    const gap = expected - this.produced;
    const pad = gap > RATE * 0.02 ? gap : 0; // ignore rounding jitter under 20 ms

    const step = inRate / RATE;
    const out = new Float32Array(pad + Math.ceil((input.length - skip) / step) + 2);
    let n = pad;
    for (let i = skip; i < input.length; i++) {
      const v = input[i];
      if (step >= 1) {
        // Down: average the input samples that fall in each output sample.
        this.acc += v;
        this.accCount++;
        this.srcPos++;
        if (this.srcPos >= step) {
          this.srcPos -= step;
          out[n++] = this.acc / this.accCount;
          this.acc = 0;
          this.accCount = 0;
        }
      } else {
        // Up: straight line between neighbours.
        while (this.srcPos < 1) {
          out[n++] = this.last + (v - this.last) * this.srcPos;
          this.srcPos += step;
        }
        this.srcPos -= 1;
      }
      this.last = v;
    }
    this.produced += n;
    return out.subarray(0, n);
  }
}

const WIN = RATE / 20; // 50 ms

function rms(pcm: Float32Array, from: number, to: number): number {
  let sum = 0;
  for (let i = from; i < to; i++) sum += pcm[i] * pcm[i];
  return Math.sqrt(sum / Math.max(1, to - from));
}

/** Where to end a chunk: the quietest 50 ms in the last `searchSec`, so no word is split. */
export function quietestCut(pcm: Float32Array, maxSamples: number, searchSec = 20): number {
  if (pcm.length <= maxSamples) return pcm.length;
  const from = Math.max(WIN, maxSamples - searchSec * RATE);
  let best = maxSamples;
  let bestLevel = Infinity;
  for (let i = from; i + WIN <= maxSamples; i += WIN / 2) {
    const level = rms(pcm, i, i + WIN);
    if (level <= bestLevel) {
      bestLevel = level;
      best = i + WIN / 2;
    }
  }
  return best;
}

/** True when nothing in the chunk is loud enough to be speech (saves free quota). */
export function isSilent(pcm: Float32Array, threshold = 0.002): boolean {
  for (let i = 0; i < pcm.length; i += WIN) {
    if (rms(pcm, i, Math.min(pcm.length, i + WIN)) > threshold) return false;
  }
  return true;
}

export function encodeWav(pcm: Float32Array): ArrayBuffer {
  const buf = new ArrayBuffer(44 + pcm.length * 2);
  const v = new DataView(buf);
  const ascii = (at: number, s: string) => [...s].forEach((c, i) => v.setUint8(at + i, c.charCodeAt(0)));
  ascii(0, "RIFF");
  v.setUint32(4, 36 + pcm.length * 2, true);
  ascii(8, "WAVEfmt ");
  v.setUint32(16, 16, true);
  v.setUint16(20, 1, true);
  v.setUint16(22, 1, true);
  v.setUint32(24, RATE, true);
  v.setUint32(28, RATE * 2, true);
  v.setUint16(32, 2, true);
  v.setUint16(34, 16, true);
  ascii(36, "data");
  v.setUint32(40, pcm.length * 2, true);
  for (let i = 0; i < pcm.length; i++) {
    const s = Math.max(-1, Math.min(1, pcm[i]));
    v.setInt16(44 + i * 2, s < 0 ? s * 0x8000 : s * 0x7fff, true);
  }
  return buf;
}
