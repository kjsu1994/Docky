export const DOCKY_LOGO_SRC = "/docky.png";

export const BrandMark = ({ className = "h-12", imageClassName = "", ratioClassName = "aspect-[4/1]" }) => (
    <span className={`inline-flex shrink-0 items-center justify-center overflow-hidden ${ratioClassName} ${className}`}>
        <img
            src={DOCKY_LOGO_SRC}
            alt="Docky"
            loading="eager"
            decoding="async"
            fetchPriority="high"
            className={`block h-full w-full object-cover object-[center_47%] ${imageClassName}`}
        />
    </span>
);

export const BrandLogo = ({ className = "", markClassName = "h-12", showText = false }) => (
    <span className={`inline-flex min-w-0 items-center gap-3 ${className}`}>
        <BrandMark className={markClassName} />
        {showText && (
            <span className="min-w-0 leading-tight">
                <span className="block text-lg font-extrabold tracking-tight text-ink">Docky</span>
                <span className="block text-[10px] font-semibold uppercase tracking-[0.18em] text-primary-600 dark:text-primary-300">
                    docky.co.kr
                </span>
            </span>
        )}
    </span>
);
