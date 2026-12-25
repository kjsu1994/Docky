import { useState } from "react";
import { Check, Copy } from "lucide-react";
import { notifySuccess } from "../utils/toast.js";

const INLINE_TOKEN_PATTERN = /(\*\*[^*]+\*\*|`[^`\n]+`|https?:\/\/[^\s<>"')]+)/g;

const renderInline = (text, isMe) => {
    const parts = String(text || "").split(INLINE_TOKEN_PATTERN);
    return parts.map((part, index) => {
        if (!part) return null;
        if (part.startsWith("**") && part.endsWith("**") && part.length > 4) {
            return <strong key={index} className="font-extrabold">{part.slice(2, -2)}</strong>;
        }
        if (part.startsWith("`") && part.endsWith("`") && part.length > 2) {
            return (
                <code
                    key={index}
                    className={`rounded px-1.5 py-0.5 font-mono text-[0.85em] ${
                        isMe ? "bg-white/15 text-white" : "bg-control text-ink"
                    }`}
                >
                    {part.slice(1, -1)}
                </code>
            );
        }
        if (/^https?:\/\//i.test(part)) {
            return (
                <a
                    key={index}
                    href={part}
                    target="_blank"
                    rel="noopener noreferrer"
                    className={`underline underline-offset-2 break-all ${
                        isMe ? "text-white/95 hover:text-white" : "text-primary-600 hover:text-primary-700 dark:text-primary-300"
                    }`}
                >
                    {part}
                </a>
            );
        }
        return part;
    });
};

const CodeBlock = ({ lang, code }) => {
    const [copied, setCopied] = useState(false);

    const handleCopy = async () => {
        try {
            await navigator.clipboard?.writeText?.(code);
            setCopied(true);
            notifySuccess("코드를 복사했습니다.");
            window.setTimeout(() => setCopied(false), 1500);
        } catch {
            // Ignore clipboard failure
        }
    };

    return (
        <div className="my-2 overflow-hidden rounded-xl border border-line bg-slate-950 text-slate-100">
            <div className="flex items-center justify-between border-b border-slate-800 bg-slate-900 px-3 py-1.5 text-[10px] font-bold text-slate-400">
                <span>{lang || "code"}</span>
                <button
                    type="button"
                    onClick={handleCopy}
                    className="inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-slate-300 transition hover:bg-slate-800 hover:text-white"
                >
                    {copied ? <Check className="h-3 w-3 text-emerald-400" /> : <Copy className="h-3 w-3" />}
                    <span>{copied ? "복사됨" : "복사"}</span>
                </button>
            </div>
            <pre className="overflow-x-auto p-3 font-mono text-xs leading-relaxed">
                <code>{code}</code>
            </pre>
        </div>
    );
};

export const ChatMessageBody = ({ text, isMe = false, enableMarkdown = false }) => {
    const content = String(text || "");

    if (!enableMarkdown) {
        return (
            <div className="whitespace-pre-wrap break-words">
                {renderInline(content, isMe)}
            </div>
        );
    }

    const segments = [];
    const fencePattern = /```([a-zA-Z0-9_-]*)\n?([\s\S]*?)```/g;
    let lastIndex = 0;
    let match;

    while ((match = fencePattern.exec(content)) !== null) {
        if (match.index > lastIndex) {
            segments.push({ type: "text", value: content.slice(lastIndex, match.index) });
        }
        segments.push({
            type: "code",
            lang: match[1] || "",
            value: (match[2] || "").replace(/\n$/, ""),
        });
        lastIndex = fencePattern.lastIndex;
    }

    if (lastIndex < content.length) {
        segments.push({ type: "text", value: content.slice(lastIndex) });
    }

    return (
        <div className="space-y-1 break-words">
            {segments.map((segment, index) => {
                if (segment.type === "code") {
                    return <CodeBlock key={index} lang={segment.lang} code={segment.value} />;
                }
                return (
                    <div key={index} className="whitespace-pre-wrap break-words leading-relaxed">
                        {renderInline(segment.value, isMe)}
                    </div>
                );
            })}
        </div>
    );
};

export default ChatMessageBody;
