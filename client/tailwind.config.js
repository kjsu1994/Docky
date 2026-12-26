/** @type {import('tailwindcss').Config} */
export default {
  darkMode: [
    "variant",
    [
      ':is([data-theme="dark"] &)',
      '@media (prefers-color-scheme: dark) { :is(html:not([data-theme="light"]) &) }',
    ],
  ],
  content: ["./index.html", "./src/**/*.{js,jsx}"],
  theme: {
    extend: {
      colors: {
        brand: {
          50: "#fdf4ef",
          100: "#fbe5da",
          200: "#f5c7b2",
          300: "#eda181",
          400: "#e07752",
          500: "#c85a32",
          600: "#b04723",
          700: "#91381c",
          800: "#772f1b",
          900: "#632919",
        },
        game: {
          bg: "rgb(var(--color-game-bg) / <alpha-value>)",
          panel: "rgb(var(--color-game-panel) / <alpha-value>)",
          elevated: "rgb(var(--color-game-elevated) / <alpha-value>)",
          line: "rgb(var(--color-game-line) / <alpha-value>)",
          accent: "rgb(var(--color-game-accent) / <alpha-value>)",
          glow: "rgb(var(--color-game-glow) / <alpha-value>)",
        },
        primary: {
          50: "#fdf4ef",
          100: "#fbe5da",
          200: "#f5c7b2",
          300: "#eda181",
          400: "#e07752",
          500: "#c85a32",
          600: "#b04723",
          700: "#91381c",
          800: "#772f1b",
          900: "#632919",
        },
        secondary: {
          50: "#f8fafc",
          100: "#f1f5f9",
          200: "#e2e8f0",
          300: "#cbd5e1",
          400: "#94a3b8",
          500: "#64748b",
          600: "#475569",
          700: "#334155",
          800: "#1e293b",
          900: "#0f172a",
        },
        surface: {
          DEFAULT: "rgb(var(--color-surface) / <alpha-value>)",
          raised: "rgb(var(--color-surface-raised) / <alpha-value>)",
          overlay: "rgb(var(--color-surface-overlay) / <alpha-value>)",
        },
        ink: {
          DEFAULT: "rgb(var(--color-text) / <alpha-value>)",
          muted: "rgb(var(--color-text-muted) / <alpha-value>)",
          subtle: "rgb(var(--color-text-subtle) / <alpha-value>)",
          inverse: "rgb(var(--color-text-inverse) / <alpha-value>)",
        },
        line: {
          DEFAULT: "rgb(var(--color-border) / <alpha-value>)",
          strong: "rgb(var(--color-border-strong) / <alpha-value>)",
        },
        control: {
          DEFAULT: "rgb(var(--color-control) / <alpha-value>)",
          hover: "rgb(var(--color-control-hover) / <alpha-value>)",
        },
        focus: "rgb(var(--color-focus) / <alpha-value>)",
      },
      fontFamily: {
        sans: ['"Plus Jakarta Sans"', '"Pretendard Variable"', '"SUIT Variable"', '"Noto Sans KR"', "sans-serif"],
        serif: ['"Instrument Serif"', "Georgia", '"Noto Serif KR"', "serif"],
      },
      borderRadius: {
        panel: "var(--radius-panel)",
        control: "var(--radius-control)",
        card: "var(--radius-card)",
        modal: "var(--radius-modal)",
      },
      boxShadow: {
        card: "var(--shadow-card)",
        panel: "var(--shadow-panel)",
        modal: "var(--shadow-modal)",
      },
      animation: {
        "fade-in": "fadeIn 0.3s ease-in-out",
        "slide-up": "slideUp 0.3s ease-out",
      },
      keyframes: {
        fadeIn: {
          "0%": { opacity: "0" },
          "100%": { opacity: "1" },
        },
        slideUp: {
          "0%": { transform: "translateY(10px)", opacity: "0" },
          "100%": { transform: "translateY(0)", opacity: "1" },
        },
      },
    },
  },
  plugins: [],
};
