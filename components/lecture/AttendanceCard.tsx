import type { AttendanceRow } from '../../lib/lecture/lectureHomeTypes';
import type { calculateAttendanceStats } from '../../lib/lecture/lectureUtils';
import React from "react";
import { LazyMotion, domAnimation, m } from "framer-motion";
import Card from "../common/Card";
import { getAttendanceColor } from "../../lib/lecture/lectureUtils";

const AttendanceCard = ({ attendanceData, stats, isExpanded, onToggleExpand }: { attendanceData?: AttendanceRow[] | null; stats?: ReturnType<typeof calculateAttendanceStats> | null; isExpanded: boolean; onToggleExpand: () => void }) => {
    if (!attendanceData || !stats) return null;

    return (
        <Card className="mb-4">
            <div className="p-4">
                <div className="flex justify-between items-center mb-4">
                    <h3 className="text-lg font-semibold text-gray-800">출석 현황</h3>
                    <button
                        type="button"
                        onClick={onToggleExpand}
                        className="px-3 py-1 text-sm bg-gray-100 rounded-lg hover:bg-gray-200 transition-colors"
                    >
                        {isExpanded ? '접기' : '상세보기'}
                    </button>
                </div>

                <div className="grid grid-cols-2 gap-4 mb-4">
                    <div className="text-center">
                        <div className="text-2xl font-bold text-blue-600">
                            {stats.attendanceRate.toFixed(1)}%
                        </div>
                        <div className="text-sm text-gray-600">출석률</div>
                    </div>
                    <div className="text-center">
                        <div className="text-lg font-semibold text-gray-800">
                            {stats.totalClasses}회
                        </div>
                        <div className="text-sm text-gray-600">총 수업</div>
                    </div>
                </div>

                <div className="grid grid-cols-3 gap-2 text-sm">
                    <div className="text-center p-2 bg-green-50 rounded-lg">
                        <div className="font-semibold text-green-600">출석</div>
                        <div className="text-green-800">{stats.totalClasses - stats.lateCount - stats.absentCount}회</div>
                    </div>
                    <div className="text-center p-2 bg-yellow-50 rounded-lg">
                        <div className="font-semibold text-yellow-600">지각</div>
                        <div className="text-yellow-800">{stats.lateCount}회</div>
                    </div>
                    <div className="text-center p-2 bg-red-50 rounded-lg">
                        <div className="font-semibold text-red-600">결석</div>
                        <div className="text-red-800">{stats.absentCount}회</div>
                    </div>
                </div>

                {isExpanded && (
                    <LazyMotion features={domAnimation}>
                        <m.div
                            initial={{ opacity: 0, height: 0 }}
                            animate={{ opacity: 1, height: "auto" }}
                            exit={{ opacity: 0, height: 0 }}
                            className="mt-4 pt-4 border-t"
                        >
                            <h4 className="font-semibold text-gray-700 mb-3">출석 기록</h4>
                            <div className="space-y-2">
                                {attendanceData.map((item, index) => (
                                    <div key={item.dates ? `attendance-${item.dates}` : `idx-${index}`} className="flex items-center justify-between py-2 px-3 bg-gray-50 rounded-lg">
                                        <span className="text-sm font-medium">{item.dates || `${index + 1}주차`}</span>
                                        <div className="flex gap-x-2">
                                            {(['pgr1', 'pgr2', 'pgr3', 'pgr4'] as const).map((key) => {
                                                const status = item[key];
                                                if (!status || status === '-') return null;

                                                return (
                                                    <div
                                                        key={key}
                                                        className="size-8 rounded-full flex items-center justify-center text-white text-xs font-bold"
                                                        style={{ backgroundColor: getAttendanceColor(status) }}
                                                    >
                                                        {status}
                                                    </div>
                                                );
                                            })}
                                        </div>
                                    </div>
                                ))}
                            </div>
                        </m.div>
                    </LazyMotion>
                )}
            </div>
        </Card>
    );
};

export default AttendanceCard;
