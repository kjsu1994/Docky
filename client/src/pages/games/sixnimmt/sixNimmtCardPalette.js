export const sixNimmtBullsForValue = (value) => {
  const n = Number(value) || 0;
  if (n === 55) return 7;
  if (n % 11 === 0) return 5;
  if (n % 10 === 0) return 3;
  if (n % 5 === 0) return 2;
  return 1;
};

export const getSixNimmtCardTheme = (bulls) => {
  const b = Number(bulls) || 1;
  if (b >= 7) {
    return {
      tier: "legend",
      label: "전설 7벌점",
      top: "#581c87",
      bottom: "#991b1b",
      rim: "#fbbf24",
      innerFill: "rgba(30, 11, 56, 0.45)",
      numColor: "#fef3c7",
      pipColor: "#fbbf24",
      badgeBg: "#78350f",
      badgeText: "#fde68a",
    };
  }
  if (b >= 5) {
    return {
      tier: "crimson",
      label: "고위험 5벌점",
      top: "#fff1f2",
      bottom: "#fecdd3",
      rim: "#e11d48",
      innerFill: "rgba(255, 255, 255, 0.78)",
      numColor: "#881337",
      pipColor: "#e11d48",
      badgeBg: "#ffe4e6",
      badgeText: "#be123c",
    };
  }
  if (b >= 3) {
    return {
      tier: "copper",
      label: "주의 3벌점",
      top: "#fff7ed",
      bottom: "#fed7aa",
      rim: "#ea580c",
      innerFill: "rgba(255, 255, 255, 0.8)",
      numColor: "#7c2d12",
      pipColor: "#ea580c",
      badgeBg: "#ffedd5",
      badgeText: "#c2410c",
    };
  }
  if (b >= 2) {
    return {
      tier: "amber",
      label: "2벌점",
      top: "#fefce8",
      bottom: "#fef08a",
      rim: "#ca8a04",
      innerFill: "rgba(255, 255, 255, 0.82)",
      numColor: "#713f12",
      pipColor: "#ca8a04",
      badgeBg: "#fef9c3",
      badgeText: "#a16207",
    };
  }
  return {
    tier: "alpen",
    label: "1벌점",
    top: "#ffffff",
    bottom: "#e2e8f0",
    rim: "#0f766e",
    innerFill: "rgba(255, 255, 255, 0.88)",
    numColor: "#0f172a",
    pipColor: "#0f766e",
    badgeBg: "#ccfbf1",
    badgeText: "#115e59",
  };
};
