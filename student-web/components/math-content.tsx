"use client";

import { useEffect, useRef } from "react";

type MathJaxRuntime = {
  tex?: {
    inlineMath?: [string, string][];
    displayMath?: [string, string][];
    processEscapes?: boolean;
    packages?: Record<string, string[]>;
  };
  chtml?: {
    scale?: number;
  };
  typesetPromise?: (nodes?: HTMLElement[]) => Promise<void>;
  typesetClear?: (nodes?: HTMLElement[]) => void;
  startup?: { typeset?: boolean; promise?: Promise<void> };
};

declare global {
  interface Window {
    MathJax?: MathJaxRuntime;
    __hscMathJaxPromise?: Promise<void>;
  }
}

function ensureMathJax(): Promise<void> {
  if (typeof window === "undefined") return Promise.resolve();
  if (typeof window.MathJax?.typesetPromise === "function") {
    return Promise.resolve();
  }

  if (!window.__hscMathJaxPromise) {
    window.MathJax = {
      tex: {
        inlineMath: [
          ["$", "$"],
          ["\\(", "\\)"],
        ],
        displayMath: [
          ["$$", "$$"],
          ["\\[", "\\]"],
        ],
        processEscapes: true,
        packages: { "[+]": ["ams"] },
      },
      chtml: { scale: 1.02 },
      startup: { typeset: false },
    };

    window.__hscMathJaxPromise = new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = "https://cdn.jsdelivr.net/npm/mathjax@3/es5/tex-chtml.js";
      script.async = true;
      script.onload = () => {
        const ready = window.MathJax?.startup?.promise;
        if (ready) {
          ready.then(() => resolve()).catch(reject);
        } else {
          resolve();
        }
      };
      script.onerror = () => {
        window.__hscMathJaxPromise = undefined;
        reject(new Error("MathJax failed to load"));
      };
      document.head.appendChild(script);
    });
  }

  return window.__hscMathJaxPromise;
}

export function MathContent({
  html,
  className = "",
}: {
  html?: string | null;
  className?: string;
}) {
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const node = ref.current;
    if (!node) return;

    const source = html || "";
    node.textContent = source;

    const hasMath =
      /(\$|\\\(|\\\[|\\begin\{|[A-Za-z0-9][_^](?:\{|[A-Za-z0-9]))/.test(source);
    if (!hasMath) return;

    let cancelled = false;

    ensureMathJax()
      .then(() => {
        if (!cancelled && typeof window.MathJax?.typesetPromise === "function") {
          return window.MathJax.typesetPromise([node]);
        }
      })
      .catch(() => {});

    return () => {
      cancelled = true;
      if (typeof window.MathJax?.typesetClear === "function") {
        window.MathJax.typesetClear([node]);
      }
    };
  }, [html]);

  return (
    <div
      ref={ref}
      className={`math-content ${className}`}
      style={{ whiteSpace: "pre-wrap" }}
    />
  );
}