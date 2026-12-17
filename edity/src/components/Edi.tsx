"use client";
import type { CSSProperties } from "react";

export type EdiState = "idle" | "thinking" | "working" | "happy" | "asking" | "oops";

type Props = {
  state?: EdiState;
  /** 0..1, only used in "working": rays spin faster as it finishes. */
  progress?: number;
  /** Show a waving hand (Home screen). */
  wave?: boolean;
  size?: number;
  className?: string;
};

const RAYS = 12;

/**
 * Edi, a cheeky sun. Pure SVG + CSS animations (no Lottie).
 * Cool sunglasses on when chilled; pushed up onto the forehead when serious.
 */
export function Edi({ state = "idle", progress = 0, wave = false, size = 160, className = "" }: Props) {
  const serious = state === "thinking" || state === "asking" || state === "oops";
  const p = Math.min(1, Math.max(0, progress));
  // Spin period: 18s idle, 6s → 0.8s while working.
  const spin = state === "working" ? 6 - p * 5.2 : state === "thinking" ? 9 : 18;
  const style = { width: size, height: size, "--edi-spin": `${spin}s` } as CSSProperties;

  return (
    <div className={`edi edi--${state} ${className}`} style={style} role="img" aria-label={`Edi the sun, ${state}`}>
      <svg viewBox="0 0 200 200" width={size} height={size} overflow="visible">
        <defs>
          <radialGradient id="edi-body" cx="40%" cy="35%" r="70%">
            <stop offset="0%" stopColor="#FFE08A" />
            <stop offset="55%" stopColor="#FFC53D" />
            <stop offset="100%" stopColor="#FF8A1F" />
          </radialGradient>
        </defs>

        {state === "working" && (
          <g className="edi-progress">
            <circle cx="100" cy="100" r="96" fill="none" stroke="#2B1D0E" strokeOpacity="0.08" strokeWidth="6" />
            <circle
              cx="100" cy="100" r="96" fill="none" stroke="#FF8A1F" strokeWidth="6" strokeLinecap="round"
              strokeDasharray={`${p * 603} 603`} transform="rotate(-90 100 100)"
            />
          </g>
        )}

        <g className="edi-rays">
          {Array.from({ length: RAYS }, (_, i) => (
            <rect
              key={i} x="94" y="6" width="12" height="26" rx="6" fill="#FFC53D"
              transform={`rotate(${(360 / RAYS) * i} 100 100)`}
            />
          ))}
        </g>

        <g className="edi-body">
          <circle cx="100" cy="100" r="58" fill="url(#edi-body)" />
          {/* cheeks */}
          <ellipse cx="68" cy="116" rx="9" ry="6" fill="#FF8A1F" opacity="0.45" />
          <ellipse cx="132" cy="116" rx="9" ry="6" fill="#FF8A1F" opacity="0.45" />

          {/* eyes (visible when glasses are pushed up) */}
          <g className="edi-eyes">
            <ellipse cx="80" cy="92" rx="6" ry="8" fill="#2B1D0E" />
            <ellipse cx="120" cy="92" rx="6" ry="8" fill="#2B1D0E" />
            <circle cx="82" cy="89" r="2" fill="#fff" />
            <circle cx="122" cy="89" r="2" fill="#fff" />
          </g>
          {state === "asking" && (
            <path d="M110 74 q10 -8 20 -2" stroke="#2B1D0E" strokeWidth="4" fill="none" strokeLinecap="round" />
          )}

          {/* mouth */}
          {state === "oops" ? (
            <path d="M80 128 q7 -6 13 0 t14 0 t13 0" stroke="#2B1D0E" strokeWidth="5" fill="none" strokeLinecap="round" />
          ) : state === "thinking" || state === "asking" ? (
            <path d="M88 126 q12 6 24 0" stroke="#2B1D0E" strokeWidth="5" fill="none" strokeLinecap="round" />
          ) : (
            <path d="M72 114 q28 34 56 0 z" fill="#2B1D0E" className="edi-grin" />
          )}

          {/* sunglasses */}
          <g className={`edi-shades ${serious ? "edi-shades--up" : ""}`}>
            <path d="M60 88 h80" stroke="#2B1D0E" strokeWidth="5" strokeLinecap="round" />
            <rect x="60" y="82" width="34" height="22" rx="10" fill="#2B1D0E" />
            <rect x="106" y="82" width="34" height="22" rx="10" fill="#2B1D0E" />
            <path d="M66 88 l8 0" stroke="#fff" strokeOpacity="0.5" strokeWidth="3" strokeLinecap="round" />
            <path d="M112 88 l8 0" stroke="#fff" strokeOpacity="0.5" strokeWidth="3" strokeLinecap="round" />
          </g>
        </g>

        {wave && (
          <g className="edi-hand">
            <circle cx="166" cy="128" r="13" fill="#FFC53D" stroke="#FF8A1F" strokeWidth="3" />
          </g>
        )}

        {state === "thinking" && (
          <g className="edi-dots" fill="#2B1D0E">
            <circle cx="150" cy="46" r="5" />
            <circle cx="166" cy="34" r="5" />
            <circle cx="182" cy="22" r="5" />
          </g>
        )}
      </svg>
    </div>
  );
}
