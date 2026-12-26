import { lazy, Suspense, useState } from "react";
import { Bath, Car, Library, Shield, Stethoscope } from "lucide-react";
import { LoadingSpinner } from "../../components/LoadingSpinner.jsx";
import { PageHeader, SegmentedTabs } from "../../components/ui/PlatformPrimitives.jsx";

const ParkingFinder = lazy(() => import("./ParkingFinder.jsx").then((module) => ({ default: module.ParkingFinder })));
const RestroomFinder = lazy(() => import("./RestroomFinder.jsx").then((module) => ({ default: module.RestroomFinder })));
const LibraryFinder = lazy(() => import("./LibraryFinder.jsx").then((module) => ({ default: module.LibraryFinder })));
const BunkerFinder = lazy(() => import("./BunkerFinder.jsx").then((module) => ({ default: module.BunkerFinder })));
const MedicalFinder = lazy(() => import("./MedicalFinder.jsx").then((module) => ({ default: module.MedicalFinder })));

const FACILITY_TABS = [
    { value: "parking", label: "주차장", icon: Car },
    { value: "restroom", label: "화장실", icon: Bath },
    { value: "library", label: "도서관", icon: Library },
    { value: "bunker", label: "대피소", icon: Shield },
    { value: "medical", label: "의료시설", icon: Stethoscope },
];

export const FacilityFinder = () => {
    const [activeTab, setActiveTab] = useState("parking");

    return (
        <div className="space-y-6 pb-10">
            <div className="surface-panel space-y-4 p-5 sm:p-6">
                <PageHeader
                    title="주변 찾기"
                    description="주차장, 공중화장실, 도서관, 민방위 대피소, 의료시설을 한 화면에서 빠르게 검색하세요."
                />
                <SegmentedTabs
                    ariaLabel="편의시설 유형"
                    value={activeTab}
                    onChange={setActiveTab}
                    items={FACILITY_TABS}
                />
            </div>

            <Suspense fallback={<div className="surface-panel p-10"><LoadingSpinner text="편의시설 지도와 목록을 불러오는 중..." /></div>}>
                {activeTab === "parking" && <ParkingFinder />}
                {activeTab === "restroom" && <RestroomFinder />}
                {activeTab === "library" && <LibraryFinder />}
                {activeTab === "bunker" && <BunkerFinder />}
                {activeTab === "medical" && <MedicalFinder />}
            </Suspense>
        </div>
    );
};

export default FacilityFinder;
