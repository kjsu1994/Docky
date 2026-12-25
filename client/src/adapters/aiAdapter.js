import api, { getApiErrorMessage } from "../utils/api.js";

const extractPayload = (response) => response?.data?.data ?? response?.data ?? {};

export const aiAdapter = {
    async chat({ messages, temperature = 0.4, maxTokens = 512 } = {}) {
        const response = await api.post("/ai/chat", {
            messages,
            temperature,
            max_tokens: maxTokens,
        });
        const data = extractPayload(response);
        const choiceContent =
            data?.reply ||
            data?.message?.content ||
            data?.choices?.[0]?.message?.content ||
            "";
        return {
            reply: String(choiceContent || "").trim(),
            model: data?.model || "",
            latencyMs: Number(data?.latency_ms ?? data?.latencyMs ?? 0),
        };
    },

    async askGameRuleQuestion({ gameTitle, gameCode, variantCode = "", summary = "", question }) {
        const contextParts = [
            `게임: ${gameTitle || gameCode || "보드게임"}`,
            variantCode ? `적용 변형/규칙: ${variantCode}` : "",
            summary ? `요약: ${summary}` : "",
        ].filter(Boolean);

        return this.chat({
            messages: [
                {
                    role: "system",
                    content:
                        "당신은 Docky 보드게임 규칙 도우미입니다. 질문에 대해 공식 규칙 기준으로 간결하고 명확하게 한국어로 답변하세요. 3~5문장 또는 짧은 항목으로 핵심만 안내합니다.\n" +
                        contextParts.join("\n"),
                },
                {
                    role: "user",
                    content: String(question || "").trim(),
                },
            ],
            temperature: 0.3,
            maxTokens: 480,
        });
    },
};

export const aiErrorMessage = (error, fallback = "AI 응답을 불러오지 못했습니다.") =>
    getApiErrorMessage(error, fallback);

export default aiAdapter;
