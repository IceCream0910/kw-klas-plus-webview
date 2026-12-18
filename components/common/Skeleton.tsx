import type { CSSProperties } from 'react';
import { UI_CONSTANTS } from '../../lib/core/constants';

interface SkeletonDimensions {
    width?: CSSProperties['width'];
    height?: CSSProperties['height'];
    style?: CSSProperties;
}

interface SkeletonProps extends SkeletonDimensions {
    className?: string;
}

interface SkeletonGroupProps {
    items: readonly SkeletonDimensions[];
    className?: string;
}

function Skeleton({ width = '100%', height = UI_CONSTANTS.SKELETON_HEIGHT.MEDIUM, className = '', style = {} }: SkeletonProps) {
    return (
        <div
            className={`skeleton ${className}`}
            style={{
                width,
                height,
                ...style
            }}
       />
    );
}

function SkeletonGroup({ items, className = '' }: SkeletonGroupProps) {
    return (
        <div className={className}>
            {items.map((item, index) => (
                <Skeleton
                    key={index}
                    width={item.width}
                    height={item.height}
                    className="skeleton-group-placeholder" style={{ ...item.style }}
               />
            ))}
        </div>
    );
}

export const SkeletonLayouts = {
    Card: () => (
        <Skeleton height={UI_CONSTANTS.SKELETON_HEIGHT.LARGE} />
    ),

    NoticeList: () => (
        <SkeletonGroup
            items={[
                { height: UI_CONSTANTS.SKELETON_HEIGHT.MEDIUM },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.MEDIUM },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.MEDIUM },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.MEDIUM },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.MEDIUM },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.MEDIUM }
            ]}
       />
    ),

    GradeCard: () => (
        <Skeleton height="70px" />
    ),

    CafeteriaInfo: () => (
        <SkeletonGroup
            items={[
                { height: UI_CONSTANTS.SKELETON_HEIGHT.SMALL, width: '30%', style: { marginTop: '-10px' } },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.SMALL, width: '50%' },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.SMALL, width: '40%' },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.SMALL, width: '70%', style: { marginBottom: '20px' } }
            ]}
       />
    ),

    CurrentStatus: () => (
        <SkeletonGroup
            items={[
                { height: '30px', width: '30%', style: { marginBottom: '10px' } },
                { height: UI_CONSTANTS.SKELETON_HEIGHT.SMALL, width: '60%' }
            ]}
       />
    ),

    Chart: () => (
        <Skeleton height="200px" />
    ),

    AdvisorInfo: () => (
        <Skeleton height={UI_CONSTANTS.SKELETON_HEIGHT.EXTRA_LARGE} />
    ),

    Timetable: () => (
        <div className="tw:grid tw:grid-cols-[repeat(5,1fr)] tw:gap-[4px] tw:p-[15px]">

            {Array.from({ length: 5 }).map((_, hour) => (
                <div key={`row-${hour}`} className="tw:contents">
                    {Array.from({ length: 5 }).map((_, day) => (
                        <Skeleton key={`cell-${day}-${hour}`} height="80px" />
                    ))}
                </div>
            ))}
        </div>
    ),

    IdCard: () => (
        <div className="skeleton-id-card">
            <div className="skeleton-id-header">
                <Skeleton width="100px" height="130px" className="skeleton-id-photo" />
                <div className="skeleton-id-details">
                    <Skeleton width="60%" height="30px" className="skeleton-id-name" />
                    <Skeleton width="40%" height="20px" className="skeleton-id-subtitle" />
                    <Skeleton width="70%" height="15px" className="skeleton-id-metadata" />
                    <Skeleton width="50%" height="15px" />
                </div>
            </div>
            <Skeleton width="100%" height="50px" />
        </div>
    )
};

export default Skeleton;
