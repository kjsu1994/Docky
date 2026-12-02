export const TELESTRATIONS_PROMPT_IDEAS = [
  "달 위에서 라면을 먹는 고양이",
  "비 오는 날 우산 쓴 공룡",
  "커피를 마시는 중세 기사",
  "로켓을 타고 출근하는 펭귄",
  "화산 앞에서 캠핑하는 로봇",
  "무지개 다리를 건너는 강아지",
  "해적선에서 피자를 굽는 문어",
  "눈사람과 눈싸움하는 마법사",
  "잠수함을 운전하는 고양이 선장",
  "숲속 텐트에서 기타 치는 공룡",
  "풍선을 타고 날아가는 강아지",
  "빵집에서 케이크를 고르는 마법사",
  "달나라에서 피크닉하는 탐험가",
  "책을 읽으며 라면 끓이는 기사",
  "무지개 아래에서 사진 찍는 고양이",
  "우주선을 수리하는 꼬마 로봇",
  "피자를 들고 달리는 배고픈 공룡",
  "산 정상에서 기타를 연주하는 마법사",
  "자동차 지붕 위에서 낮잠 자는 고양이",
  "카메라를 든 여행자 펭귄",
  "바닷속 잠수함에서 라면 먹는 우주인",
  "눈사람에게 우산을 씌워주는 기사",
  "카페 창가에서 비를 보는 고양이",
  "우주에서 케이크를 굽는 요리사 로봇",
  "달 위 빵집에서 크루아상 굽는 마법사",
  "캠핑장 모닥불 옆에서 라면 먹는 강아지",
  "별빛 아래에서 하트 풍선 날리는 로봇",
  "폭우 속 시장에서 우산 파는 문어",
];

export const pickRandomIdeas = (count = 3, exclude = []) => {
  const excluded = new Set(exclude);
  const pool = TELESTRATIONS_PROMPT_IDEAS.filter((item) => !excluded.has(item));
  const source = pool.length >= count ? [...pool] : [...TELESTRATIONS_PROMPT_IDEAS];
  for (let i = source.length - 1; i > 0; i -= 1) {
    const j = Math.floor(Math.random() * (i + 1));
    [source[i], source[j]] = [source[j], source[i]];
  }
  return source.slice(0, count);
};

export const TELESTRATIONS_REACTIONS = [
  { code: "LAUGH", emoji: "😂", label: "빵터짐" },
  { code: "ART", emoji: "🎨", label: "금손" },
  { code: "TWIST", emoji: "🤯", label: "반전" },
  { code: "CLAP", emoji: "👏", label: "명작" },
];

export const TELESTRATIONS_EVENT_LABELS = {
  GAME_STARTED: "게임 시작",
  PROMPT_SUBMITTED: "시작 문장 제출",
  DRAW_SUBMITTED: "그림 제출",
  GUESS_SUBMITTED: "추측 제출",
  STEP_STARTED: "단계 전환",
  REVEAL_STARTED: "스케치북 공개",
  GAME_FINISHED: "게임 종료",
};

export const GOUACHE_PALETTE = [
  { hex: "#1e293b", name: "먹색" },
  { hex: "#dc2626", name: "크림슨" },
  { hex: "#f97316", name: "탠저린" },
  { hex: "#eab308", name: "선플라워" },
  { hex: "#16a34a", name: "에메랄드" },
  { hex: "#0ea5e9", name: "스카이" },
  { hex: "#2563eb", name: "코발트" },
  { hex: "#7c3aed", name: "라벤더" },
  { hex: "#ec4899", name: "로즈핑크" },
  { hex: "#92400e", name: "브라운" },
  { hex: "#fdba74", name: "살구" },
  { hex: "#ffffff", name: "화이트" },
];

export const BRUSH_PRESETS = [
  { size: 3, label: "세필" },
  { size: 6, label: "펜" },
  { size: 12, label: "마커" },
  { size: 22, label: "굵은붓" },
];
