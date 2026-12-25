import { Color, ShaderMaterial } from "three";

const VERTEX_SHADER = `
  varying vec2 vWorldXZ;
  varying float vDist;
  uniform float uTime;

  void main() {
    vec4 worldPos = modelMatrix * vec4(position, 1.0);
    float dist = length(worldPos.xz);
    float wave = sin(worldPos.x * 0.7 + uTime * 1.65) * 0.055
               + cos(worldPos.z * 0.65 - uTime * 1.35) * 0.045;
    float edgeFactor = smoothstep(4.6, 8.5, dist);
    worldPos.y += wave * edgeFactor;
    vWorldXZ = worldPos.xz;
    vDist = dist;
    gl_Position = projectionMatrix * viewMatrix * worldPos;
  }
`;

const FRAGMENT_SHADER = `
  varying vec2 vWorldXZ;
  varying float vDist;

  uniform float uTime;
  uniform vec3 uShallowColor;
  uniform vec3 uMidColor;
  uniform vec3 uDeepColor;
  uniform vec3 uFoamColor;
  uniform vec3 uSparkleColor;

  float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
  }

  void main() {
    // 얕은 석호 -> 중간 청록 -> 외곽 깊은 바다
    float t1 = smoothstep(4.2, 8.8, vDist);
    float t2 = smoothstep(8.2, 19.5, vDist);
    vec3 col = mix(uShallowColor, uMidColor, t1);
    col = mix(col, uDeepColor, t2);

    // 섬 해안선 파도 거품 링 (부드러운 2중 리플)
    float shoreDist = vDist - 5.95;
    float foamWave1 = sin(shoreDist * 6.5 - uTime * 2.15 + sin(atan(vWorldXZ.y, vWorldXZ.x) * 6.0) * 0.45);
    float foamBand = smoothstep(0.55, 0.94, foamWave1) * exp(-max(0.0, shoreDist) * 1.15) * step(-0.35, shoreDist);
    float innerFoam = smoothstep(0.45, 0.0, abs(shoreDist - 0.12)) * 0.48;
    float totalFoam = clamp(foamBand * 0.72 + innerFoam, 0.0, 0.9);
    col = mix(col, uFoamColor, totalFoam);

    // 수면 잔물결 패턴 + 태양/달빛 스파클
    float rippleA = sin(vWorldXZ.x * 1.6 + vWorldXZ.y * 1.1 + uTime * 1.4);
    float rippleB = cos(vWorldXZ.x * 1.2 - vWorldXZ.y * 1.5 - uTime * 1.15);
    float caustic = smoothstep(0.62, 0.98, (rippleA * rippleB + 1.0) * 0.5);
    col += uSparkleColor * caustic * (0.14 * (1.0 - t2 * 0.55));

    // 부드러운 원형 물빛 반짝임 (사각 셀 아티팩트 제거)
    vec2 uvSpark = vWorldXZ * 1.15 + vec2(uTime * 0.1, -uTime * 0.07);
    vec2 cell = floor(uvSpark);
    vec2 f = fract(uvSpark) - 0.5;
    float dotGlow = smoothstep(0.26, 0.0, length(f));
    float spark = step(0.88, hash21(cell)) * dotGlow * smoothstep(0.25, 1.0, sin(uTime * 3.4 + cell.x * 4.3 + cell.y * 2.9));
    col += uSparkleColor * spark * 0.42 * (1.0 - t2 * 0.65);

    // 원경 페이드 비네팅
    float outerFade = 1.0 - smoothstep(24.0, 44.0, vDist) * 0.35;
    col *= outerFade;

    gl_FragColor = vec4(col, 1.0);
  }
`;

export const OCEAN_MOODS = {
  day: {
    shallow: "#2dd4bf",
    mid: "#0284c7",
    deep: "#0f2e5a",
    foam: "#ecfeff",
    sparkle: "#fef08a",
  },
  night: {
    shallow: "#0d9488",
    mid: "#0c4a6e",
    deep: "#020617",
    foam: "#67e8f9",
    sparkle: "#38bdf8",
  },
  sunset: {
    shallow: "#14b8a6",
    mid: "#0369a1",
    deep: "#1e1b4b",
    foam: "#fef3c7",
    sparkle: "#fbbf24",
  },
};

export const createOceanMaterial = (mood = "day") => {
  const palette = OCEAN_MOODS[mood] || OCEAN_MOODS.day;
  return new ShaderMaterial({
    vertexShader: VERTEX_SHADER,
    fragmentShader: FRAGMENT_SHADER,
    uniforms: {
      uTime: { value: 0 },
      uShallowColor: { value: new Color(palette.shallow) },
      uMidColor: { value: new Color(palette.mid) },
      uDeepColor: { value: new Color(palette.deep) },
      uFoamColor: { value: new Color(palette.foam) },
      uSparkleColor: { value: new Color(palette.sparkle) },
    },
  });
};

export const updateOceanMood = (material, mood = "day") => {
  if (!material?.uniforms) return;
  const palette = OCEAN_MOODS[mood] || OCEAN_MOODS.day;
  material.uniforms.uShallowColor.value.set(palette.shallow);
  material.uniforms.uMidColor.value.set(palette.mid);
  material.uniforms.uDeepColor.value.set(palette.deep);
  material.uniforms.uFoamColor.value.set(palette.foam);
  material.uniforms.uSparkleColor.value.set(palette.sparkle);
};
