import { getBuildingMapUrl } from '../../lib/lecture/lectureUtils';

export const BUILDING_DATA: Readonly<Record<string, { meshName: string; label: string }>> = {
    '화도': { meshName: 'TPX_Buildings_mesh9', label: '화도관' },
    '비마': { meshName: 'TPX_Buildings_mesh0', label: '비마관' },
    '복지': { meshName: 'TPX_Buildings_mesh16', label: '복지관' },
    '기념': { meshName: 'TPX_Buildings_mesh18', label: '기념관' },
    '옥의': { meshName: 'TPX_Buildings_mesh17', label: '옥의관' },
    '새빛': { meshName: 'TPX_Buildings_mesh7', label: '새빛관' },
    '참빛': { meshName: 'TPX_Buildings_mesh5', label: '참빛관' },
    '문화': { meshName: 'TPX_Buildings_mesh33', label: '문화관' },
    '연구': { meshName: 'TPX_Buildings_mesh34', label: '연구관' },
    '한울': { meshName: 'TPX_Buildings_mesh23', label: '한울관' },
    '누리': { meshName: 'TPX_Buildings_mesh39', label: '누리관' },
};

export function findBuildingKey(buildingName: unknown) {
    if (typeof buildingName !== 'string') return null;
    if (Object.hasOwn(BUILDING_DATA, buildingName)) return buildingName;
    return Object.keys(BUILDING_DATA).find(key => buildingName.includes(key)) ?? null;
}

export function getBuildingLabel(buildingName?: string | null) {
    return BUILDING_DATA[findBuildingKey(buildingName)!]?.label ?? buildingName ?? null;
}

export function resolveBuildingMapUrl(buildingName?: string | null) {
    const key = findBuildingKey(buildingName);
    return key ? getBuildingMapUrl(key) : null;
}
