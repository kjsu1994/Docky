import { CanvasTexture, RepeatWrapping, SRGBColorSpace } from "three";

const textureCache = new Map();

const makeCachedCanvasTexture = (key, width, height, drawFn, { repeatX = 1, repeatY = 1 } = {}) => {
  if (textureCache.has(key)) return textureCache.get(key);
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext("2d");
  if (ctx) drawFn(ctx, width, height);
  const tex = new CanvasTexture(canvas);
  tex.colorSpace = SRGBColorSpace;
  tex.anisotropy = 8;
  tex.userData = { sharedCache: true };
  if (repeatX !== 1 || repeatY !== 1) {
    tex.wrapS = RepeatWrapping;
    tex.wrapT = RepeatWrapping;
    tex.repeat.set(repeatX, repeatY);
  }
  tex.needsUpdate = true;
  textureCache.set(key, tex);
  return tex;
};

export const createWoodTexture = ({
  base = "#5c341d",
  grain = "#3e2111",
  highlight = "#7c4a2b",
  repeatX = 2,
  repeatY = 2,
} = {}) =>
  makeCachedCanvasTexture(
    `wood:${base}:${grain}:${highlight}:${repeatX}:${repeatY}`,
    256,
    256,
    (ctx, w, h) => {
      const grad = ctx.createLinearGradient(0, 0, w, h);
      grad.addColorStop(0, base);
      grad.addColorStop(0.5, highlight);
      grad.addColorStop(1, base);
      ctx.fillStyle = grad;
      ctx.fillRect(0, 0, w, h);

      for (let i = 0; i < 42; i += 1) {
        const y = (i / 42) * h;
        ctx.beginPath();
        ctx.moveTo(0, y);
        for (let x = 0; x <= w; x += 32) {
          const wave = Math.sin(x * 0.025 + i * 0.7) * 3.5;
          ctx.lineTo(x, y + wave);
        }
        ctx.strokeStyle = i % 3 === 0 ? grain : "rgba(255,235,205,0.08)";
        ctx.lineWidth = i % 4 === 0 ? 2.6 : 1.3;
        ctx.stroke();
      }
    },
    { repeatX, repeatY },
  );

export const createFeltTexture = ({
  base = "#0f5132",
  edge = "#083520",
  speckle = "rgba(255,255,255,0.04)",
  repeatX = 3,
  repeatY = 3,
} = {}) =>
  makeCachedCanvasTexture(
    `felt:${base}:${edge}:${repeatX}:${repeatY}`,
    256,
    256,
    (ctx, w, h) => {
      const grad = ctx.createRadialGradient(w * 0.5, h * 0.5, 12, w * 0.5, h * 0.5, w * 0.75);
      grad.addColorStop(0, base);
      grad.addColorStop(1, edge);
      ctx.fillStyle = grad;
      ctx.fillRect(0, 0, w, h);

      // 결정론적 미세 직조 질감
      let seed = 1337;
      const rand = () => {
        seed = (seed * 16807) % 2147483647;
        return (seed - 1) / 2147483646;
      };
      ctx.fillStyle = speckle;
      for (let i = 0; i < 1600; i += 1) {
        ctx.fillRect(rand() * w, rand() * h, 1.5, 1.5);
      }
    },
    { repeatX, repeatY },
  );

export const createMarbleTexture = ({
  base = "#1e293b",
  vein = "rgba(251,191,36,0.22)",
  soft = "#0f172a",
} = {}) =>
  makeCachedCanvasTexture(`marble:${base}:${vein}:${soft}`, 256, 256, (ctx, w, h) => {
    const grad = ctx.createLinearGradient(0, 0, w, h);
    grad.addColorStop(0, base);
    grad.addColorStop(1, soft);
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, w, h);

    for (let i = 0; i < 9; i += 1) {
      ctx.beginPath();
      let x = (i * 37) % w;
      let y = 0;
      ctx.moveTo(x, y);
      while (y < h) {
        y += 22;
        x += Math.sin(y * 0.04 + i) * 18;
        ctx.lineTo(x, y);
      }
      ctx.strokeStyle = vein;
      ctx.lineWidth = i % 3 === 0 ? 2.2 : 1.1;
      ctx.stroke();
    }
  });

export const createRoundTokenTexture = ({
  text = "",
  subText = "",
  bg = "#fef3c7",
  rim = "#92400e",
  ink = "#1e293b",
  accent = "#f59e0b",
} = {}) =>
  makeCachedCanvasTexture(
    `token:${text}:${subText}:${bg}:${rim}:${ink}:${accent}`,
    320,
    320,
    (ctx, w, h) => {
      ctx.scale(2, 2);
      const cx = 80;
      const cy = 80;
      ctx.fillStyle = rim;
      ctx.fillRect(0, 0, 160, 160);

      ctx.beginPath();
      ctx.arc(cx, cy, 72, 0, Math.PI * 2);
      ctx.fillStyle = bg;
      ctx.fill();
      ctx.lineWidth = 8;
      ctx.strokeStyle = rim;
      ctx.stroke();

      ctx.beginPath();
      ctx.arc(cx, cy, 60, 0, Math.PI * 2);
      ctx.lineWidth = 2.5;
      ctx.strokeStyle = accent;
      ctx.stroke();

      ctx.fillStyle = ink;
      ctx.textAlign = "center";
      ctx.textBaseline = "middle";
      ctx.font = subText ? "900 72px sans-serif" : "900 84px sans-serif";
      ctx.fillText(String(text), cx, subText ? cy - 10 : cy + 3);

      if (subText) {
        ctx.font = "900 28px sans-serif";
        ctx.fillStyle = accent;
        ctx.fillText(String(subText), cx, cy + 40);
      }
    },
  );

export const createCardFaceTexture = ({
  topLeft = "",
  centerMain = "",
  centerSub = "",
  footer = "",
  bg = "#ffffff",
  bgBottom = "#f1f5f9",
  border = "#cbd5e1",
  ink = "#0f172a",
  accent = "#2563eb",
  isBack = false,
} = {}) =>
  makeCachedCanvasTexture(
    `card:${isBack}:${topLeft}:${centerMain}:${centerSub}:${footer}:${bg}:${bgBottom}:${border}:${ink}:${accent}`,
    220,
    310,
    (ctx, w, h) => {
      const grad = ctx.createLinearGradient(0, 0, w, h);
      grad.addColorStop(0, bg);
      grad.addColorStop(1, bgBottom);
      ctx.fillStyle = grad;
      ctx.fillRect(0, 0, w, h);

      ctx.strokeStyle = border;
      ctx.lineWidth = 10;
      ctx.strokeRect(8, 8, w - 16, h - 16);

      if (isBack) {
        ctx.strokeStyle = accent;
        ctx.lineWidth = 3;
        ctx.strokeRect(22, 22, w - 44, h - 44);
        ctx.fillStyle = accent;
        ctx.globalAlpha = 0.22;
        for (let x = 36; x < w - 30; x += 26) {
          for (let y = 36; y < h - 30; y += 26) {
            ctx.beginPath();
            ctx.moveTo(x, y - 8);
            ctx.lineTo(x + 8, y);
            ctx.lineTo(x, y + 8);
            ctx.lineTo(x - 8, y);
            ctx.closePath();
            ctx.fill();
          }
        }
        ctx.globalAlpha = 1;
        ctx.fillStyle = ink;
        ctx.textAlign = "center";
        ctx.textBaseline = "middle";
        ctx.font = "900 32px sans-serif";
        ctx.fillText(centerMain || "DOCKY", w / 2, h / 2);
        return;
      }

      if (topLeft) {
        ctx.fillStyle = accent;
        ctx.textAlign = "left";
        ctx.textBaseline = "top";
        ctx.font = "900 44px sans-serif";
        ctx.fillText(String(topLeft), 18, 16);
      }

      ctx.fillStyle = ink;
      ctx.textAlign = "center";
      ctx.textBaseline = "middle";
      const mainStr = String(centerMain);
      ctx.font = mainStr.length > 3 ? "900 64px sans-serif" : "900 112px sans-serif";
      ctx.fillText(mainStr, w / 2, centerSub ? h * 0.48 : h * 0.52);

      if (centerSub) {
        ctx.fillStyle = accent;
        ctx.font = "900 34px sans-serif";
        ctx.fillText(String(centerSub), w / 2, h * 0.72);
      }

      if (footer) {
        ctx.fillStyle = accent;
        ctx.font = "900 28px sans-serif";
        ctx.fillText(String(footer), w / 2, h - 28);
      }
    },
  );

export const createMoneyBillTexture = ({ amount = 50000, accent = "#10b981", ink = "#064e3b" } = {}) =>
  makeCachedCanvasTexture(`bill:${amount}:${accent}:${ink}`, 220, 112, (ctx, w, h) => {
    ctx.fillStyle = "#ecfdf5";
    ctx.fillRect(0, 0, w, h);
    ctx.strokeStyle = accent;
    ctx.lineWidth = 8;
    ctx.strokeRect(6, 6, w - 12, h - 12);
    ctx.strokeStyle = ink;
    ctx.lineWidth = 2;
    ctx.strokeRect(15, 15, w - 30, h - 30);

    ctx.fillStyle = ink;
    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    ctx.font = "900 50px sans-serif";
    ctx.fillText(`$${Math.round(Number(amount || 0) / 1000)}K`, w / 2, h / 2);
  });

const PIP_LAYOUTS = {
  1: [[0.5, 0.5]],
  2: [[0.28, 0.28], [0.72, 0.72]],
  3: [[0.28, 0.28], [0.5, 0.5], [0.72, 0.72]],
  4: [[0.28, 0.28], [0.72, 0.28], [0.28, 0.72], [0.72, 0.72]],
  5: [[0.28, 0.28], [0.72, 0.28], [0.5, 0.5], [0.28, 0.72], [0.72, 0.72]],
  6: [[0.28, 0.24], [0.72, 0.24], [0.28, 0.5], [0.72, 0.5], [0.28, 0.76], [0.72, 0.76]],
};

export const createDiceFaceTexture = ({
  value = 1,
  bodyColor = "#ffffff",
  borderColor = "#cbd5e1",
  pipColor = "#0f172a",
  redPipColor = "#e11d48",
  highlightOne = true,
} = {}) =>
  makeCachedCanvasTexture(
    `die:${value}:${bodyColor}:${borderColor}:${pipColor}:${redPipColor}:${highlightOne}`,
    256,
    256,
    (ctx) => {
      ctx.scale(2, 2);
      const size = 128;
      ctx.fillStyle = borderColor;
      ctx.fillRect(0, 0, size, size);

      const pad = 8;
      const r = 18;
      ctx.beginPath();
      ctx.moveTo(pad + r, pad);
      ctx.lineTo(size - pad - r, pad);
      ctx.quadraticCurveTo(size - pad, pad, size - pad, pad + r);
      ctx.lineTo(size - pad, size - pad - r);
      ctx.quadraticCurveTo(size - pad, size - pad, size - pad - r, size - pad);
      ctx.lineTo(pad + r, size - pad);
      ctx.quadraticCurveTo(pad, size - pad, pad, size - pad - r);
      ctx.lineTo(pad, pad + r);
      ctx.quadraticCurveTo(pad, pad, pad + r, pad);
      ctx.closePath();

      ctx.fillStyle = bodyColor;
      ctx.fill();
      ctx.strokeStyle = borderColor;
      ctx.lineWidth = 3;
      ctx.stroke();

      const pips = PIP_LAYOUTS[value] || PIP_LAYOUTS[1];
      const useRed = highlightOne && (value === 1 || value === 4);
      const pipRadius = value === 1 ? 15 : 11;

      pips.forEach(([px, py]) => {
        ctx.beginPath();
        ctx.arc(px * size, py * size, pipRadius, 0, Math.PI * 2);
        ctx.fillStyle = useRed ? redPipColor : pipColor;
        ctx.fill();
      });
    },
  );
