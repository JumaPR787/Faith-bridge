/** Melodía de caja de música ("Jingle Bells", dominio público) generada con WebAudio. */
const N: Record<string, number> = { C4: 261.63, D4: 293.66, E4: 329.63, F4: 349.23, G4: 392.0 };
// [nota, duración en pulsos]
const MELODY: [string, number][] = [
  ["E4", 1], ["E4", 1], ["E4", 2], ["E4", 1], ["E4", 1], ["E4", 2],
  ["E4", 1], ["G4", 1], ["C4", 1.5], ["D4", 0.5], ["E4", 4],
  ["F4", 1], ["F4", 1], ["F4", 1.5], ["F4", 0.5], ["F4", 1], ["E4", 1], ["E4", 1], ["E4", 0.5], ["E4", 0.5],
  ["E4", 1], ["D4", 1], ["D4", 1], ["E4", 1], ["D4", 2], ["G4", 2],
];

export function startMusic(ctx: AudioContext, outputs: AudioNode[], volume = 0.05) {
  const bus = ctx.createGain();
  bus.gain.value = volume;
  outputs.forEach((o) => bus.connect(o));
  const beat = 60 / 118;
  let t = ctx.currentTime + 0.1;
  let i = 0;
  const schedule = () => {
    while (t < ctx.currentTime + 1.5) {
      const [note, beats] = MELODY[i % MELODY.length];
      const osc = ctx.createOscillator();
      const g = ctx.createGain();
      osc.type = "triangle";
      osc.frequency.value = N[note] * 2;
      g.gain.setValueAtTime(0.0001, t);
      g.gain.exponentialRampToValueAtTime(1, t + 0.01);
      g.gain.exponentialRampToValueAtTime(0.0001, t + Math.max(0.35, beats * beat * 0.9));
      osc.connect(g).connect(bus);
      osc.start(t);
      osc.stop(t + beats * beat + 0.4);
      t += beats * beat;
      i++;
      if (i % MELODY.length === 0) t += beat * 2; // pausa entre repeticiones
    }
  };
  schedule();
  const timer = setInterval(schedule, 400);
  return () => {
    clearInterval(timer);
    bus.gain.cancelScheduledValues(ctx.currentTime);
    bus.gain.setTargetAtTime(0, ctx.currentTime, 0.15);
    setTimeout(() => bus.disconnect(), 800);
  };
}
