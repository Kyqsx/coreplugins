import { useEffect, useRef } from 'react';

/** Flocos recortados do PNG original (public/art/snow). 0–7 = grandes e detalhados; 8–14 = pequenos. */
const SPRITES = Array.from({ length: 15 }, (_, i) => `/art/snow/flake-${String(i + 1).padStart(2, '0')}.png`);
const BIG = 8;
/** Quantidade de flocos numa tela Full HD, por intensidade (1 leve · 2 média · 3 nevasca). */
const COUNT: Record<number, number> = { 1: 120, 2: 260, 3: 480 };

interface Flake { x: number; y: number; size: number; vy: number; amp: number; freq: number; phase: number; rot: number; spin: number; alpha: number; img: number }

const rnd = (a: number, b: number) => a + Math.random() * (b - a);

function makeFlake(w: number, h: number, anywhere: boolean, speedMul: number): Flake {
  const d = Math.random() ** 2.2;              // profundidade: maioria longe (pequena), poucas perto (grande)
  const size = 8 + d * 38;                     // 8–46 px
  const big = size > 24 || Math.random() < 0.25;
  return {
    x: rnd(0, w), y: anywhere ? rnd(-20, h) : rnd(-size * 2, -size),
    size, vy: (45 + d * 120) * speedMul, amp: rnd(10, 14 + d * 30), freq: rnd(0.4, 1.1), phase: rnd(0, 6.28),
    rot: rnd(0, 6.28), spin: rnd(-0.5, 0.5) * (1 - d * 0.7), alpha: 0.4 + d * 0.5,
    img: big ? Math.floor(Math.random() * BIG) : BIG + Math.floor(Math.random() * (SPRITES.length - BIG)),
  };
}

/** Nevasca em canvas por cima da página (não captura cliques). Sempre animada. */
export function SnowCanvas({ intensity }: { intensity: number }) {
  const ref = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = ref.current;
    const ctx = canvas?.getContext('2d');
    if (!canvas || !ctx) return;
    let alive = true, dpr = 1, raf = 0, w = 0, h = 0, flakes: Flake[] = [], last = 0, t = 0;
    const still = false; // sempre anima: com "reduzir movimento" ligado no Windows a neve ficava parada
    const speedMul = 0.8 + 0.1 * intensity;
    const images: (HTMLImageElement | null)[] = SPRITES.map(() => null);

    const resize = () => {
      dpr = Math.min(window.devicePixelRatio || 1, 2);
      w = window.innerWidth; h = window.innerHeight;
      canvas.width = Math.round(w * dpr); canvas.height = Math.round(h * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      // proporcional à área da janela; celular recebe menos flocos
      const scale = Math.min(1, Math.max(0.5, (w * h) / (1920 * 1080)));
      const n = Math.round((COUNT[intensity] ?? COUNT[2]) * scale);
      if (n < flakes.length) flakes.length = n;
      while (flakes.length < n) flakes.push(makeFlake(w, h, true, speedMul));
      if (still) draw();
    };

    const draw = () => {
      ctx.clearRect(0, 0, w, h);
      for (const f of flakes) {
        const img = images[f.img];
        if (!img) continue;
        const x = f.x + Math.sin(t * f.freq + f.phase) * f.amp;
        ctx.globalAlpha = f.alpha;
        if (f.size < 16) { ctx.drawImage(img, x - f.size / 2, f.y - f.size / 2, f.size, f.size); continue; }
        const c = Math.cos(f.rot) * dpr, sn = Math.sin(f.rot) * dpr;
        ctx.setTransform(c, sn, -sn, c, x * dpr, f.y * dpr);
        ctx.drawImage(img, -f.size / 2, -f.size / 2, f.size, f.size);
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      }
      ctx.globalAlpha = 1;
    };

    const frame = (now: number) => {
      if (!alive) return;
      const dt = Math.min((now - (last || now)) / 1000, 0.05); last = now; t += dt;
      const wind = Math.sin(t * 0.17) * 24 + Math.sin(t * 0.43) * 10; // vento que muda devagar
      for (const f of flakes) {
        f.y += f.vy * dt; f.x += wind * dt * (0.4 + f.size / 60); f.rot += f.spin * dt;
        if (f.y - f.size > h) Object.assign(f, makeFlake(w, h, false, speedMul));
        else if (f.x < -60) f.x = w + 40; else if (f.x > w + 60) f.x = -40;
      }
      draw();
      raf = requestAnimationFrame(frame);
    };

    // carrega os sprites; começa a nevar assim que o primeiro estiver pronto
    let started = false;
    const start = () => {
      if (started || !alive) return; started = true;
      if (still) draw(); else raf = requestAnimationFrame(frame);
    };
    SPRITES.forEach((src, i) => {
      const im = new Image();
      im.onload = () => { images[i] = im; start(); if (still) draw(); };
      im.src = src; // falha de rede: o sprite é só ignorado
    });

    resize();
    window.addEventListener('resize', resize);
    return () => { alive = false; cancelAnimationFrame(raf); window.removeEventListener('resize', resize); };
  }, [intensity]);

  return <canvas ref={ref} className="snow-canvas" aria-hidden="true" />;
}
