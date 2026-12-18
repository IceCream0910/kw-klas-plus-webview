import styles from './CampusMapCanvas.module.css';
import type { ReactNode, ComponentRef } from 'react';
import type { Mesh } from 'three';
import React, { useState, useEffect, useMemo, Suspense } from 'react';
import { Canvas, useLoader, useThree } from '@react-three/fiber';
import { OrbitControls, Html, Edges, Center } from '@react-three/drei';
import { OBJLoader } from 'three/examples/jsm/loaders/OBJLoader.js';
import { BUILDING_DATA, findBuildingKey } from './campusMapData';

const CAMPUS_MAP_URL = '/campusMap.obj';

interface CampusSceneProps {
    selectedId?: string | null;
    onBuildingSelect: (building: string) => void;
}

interface CanvasErrorProps {
    onError?: (error?: Error) => void;
}

function CampusScene({ selectedId, onBuildingSelect }: CampusSceneProps) {
    const obj = useLoader(OBJLoader, CAMPUS_MAP_URL);
    const [hoveredMesh, setHoveredMesh] = useState<string | null>(null);

    const meshes = useMemo(() => obj?.children || [], [obj]);

    const activeMeshName = BUILDING_DATA[findBuildingKey(selectedId)!]?.meshName;

    return (
        <group dispose={null} rotation={[0, 0, Math.PI / 250]}>
            <Center>
                {meshes.map((child) => {
                    if (child.type !== 'Mesh') return null;
                    const { geometry } = child as Mesh;

                    const meshName = child.name;
                    const buildingKey = Object.keys(BUILDING_DATA).find(key =>
                        BUILDING_DATA[key].meshName === meshName
                    );
                    const buildingInfo = buildingKey ? BUILDING_DATA[buildingKey] : null;
                    const isGreenZone = meshName.includes('GreenAreas');
                    const isSelected = activeMeshName === meshName;
                    const isHovered = hoveredMesh === meshName;

                    // 녹지 렌더링
                    if (isGreenZone) {
                        return (
                            <mesh
                                key={meshName}
                                geometry={geometry}
                                rotation={child.rotation}
                                scale={child.scale}
                           >
                                <meshStandardMaterial
                                    color="#caf6cb"
                                    roughness={0.9}
                                    metalness={0}
                               />
                            </mesh>
                        );
                    }

                    // 건물 렌더링
                    return (
                        <mesh
                            key={meshName}
                            geometry={geometry}
                            rotation={child.rotation}
                            scale={child.scale}
                            onClick={(e) => {
                                e.stopPropagation();
                                if (buildingKey) {
                                    onBuildingSelect(buildingKey);
                                } else {
                                    console.log('Clicked Mesh:', meshName);
                                }
                            }}
                            onPointerOver={(e) => {
                                e.stopPropagation();
                                if (buildingInfo) setHoveredMesh(meshName);
                            }}
                            onPointerOut={() => setHoveredMesh(null)}
                       >
                            <meshStandardMaterial
                                color={isSelected ? '#ff8686' : (isHovered ? '#ffd2d2' : '#ffffff')}
                                roughness={0.8}
                                metalness={0.1}
                                transparent={!buildingInfo}
                                opacity={buildingInfo ? 1 : 0.1}
                           />
                            <Edges
                                threshold={15}
                                color={isSelected ? '#ff8686' : '#cccccc'}
                           />
                            {(isSelected || isHovered) && buildingInfo && (
                                <Html distanceFactor={60} position={[0, 15, 0]} center>
                                    <div className={styles.buildingLabel} style={{ background: isSelected ? '#6c8dff' : 'rgba(0,0,0,0.6)', fontWeight: isSelected ? 'bold' : 'normal' }}>
                                        {buildingInfo.label}
                                    </div>
                                </Html>
                            )}
                        </mesh>
                    );
                })}
            </Center>
        </group>
    );
}

function isWebGLAvailable() {
    if (!window.WebGL2RenderingContext) return false;
    try {
        const context = document.createElement('canvas').getContext('webgl2');
        if (!context) return false;
        context.getExtension('WEBGL_lose_context')?.loseContext();
        return true;
    } catch {
        return false;
    }
}

function CanvasContext({ onError }: CanvasErrorProps) {
    const canvas = useThree(state => state.gl.domElement);

    useEffect(() => {
        canvas.style.touchAction = 'none';
        const handleContextLost = (event: Event) => {
            event.preventDefault();
            onError?.();
        };
        canvas.addEventListener('webglcontextlost', handleContextLost);
        return () => canvas.removeEventListener('webglcontextlost', handleContextLost);
    }, [canvas, onError]);

    return null;
}

class CanvasErrorBoundary extends React.Component<CanvasErrorProps & { children: ReactNode }> {
    state = { failed: false };

    static getDerivedStateFromError() {
        return { failed: true };
    }

    componentDidCatch(error: Error) {
        // A failed OBJ request stays in the loader cache until cleared.
        useLoader.clear(OBJLoader, CAMPUS_MAP_URL);
        this.props.onError?.(error);
    }

    render() {
        return this.state.failed ? null : this.props.children;
    }
}

export default function CampusMapCanvas({ selectedId, onBuildingSelect, onError }: CampusSceneProps & CanvasErrorProps) {
    const [webGLAvailable, setWebGLAvailable] = useState<boolean | null>(null);
    const [controls, controlsRef] = useState<ComponentRef<typeof OrbitControls> | null>(null);

    useEffect(() => {
        setWebGLAvailable(isWebGLAvailable());
    }, []);

    useEffect(() => {
        if (webGLAvailable === false) onError?.(new Error('WebGL unavailable'));
    }, [webGLAvailable, onError]);

    useEffect(() => {
        if (!controls) return;
        const initialY = controls.target.y;
        const handleChange = () => {
            controls.target.y = initialY;
        };
        controls.addEventListener('change', handleChange);
        return () => controls.removeEventListener('change', handleChange);
    }, [controls]);

    if (!webGLAvailable) return null;

    return (
        <CanvasErrorBoundary onError={onError}>
            <Canvas
                camera={{ position: [0, -400, 200], fov: 55 }}
                shadows
                className={styles.canvas}
            >
                <CanvasContext onError={onError} />
                <Suspense fallback={<Html center><div className={styles.loading}>지도 로딩중...</div></Html>}>
                    <ambientLight intensity={0.7} />
                    <directionalLight position={[100, 100, 50]} intensity={1.4} castShadow />

                    <CampusScene
                        selectedId={selectedId}
                        onBuildingSelect={onBuildingSelect}
                   />

                    <OrbitControls
                        ref={controlsRef}
                        makeDefault
                        target={[0, 0, 0]}
                        minPolarAngle={Math.PI / 1.25}
                        maxPolarAngle={Math.PI / 1.25}
                        enableRotate={false}
                        enablePan={true}
                        screenSpacePanning={true}
                        panSpeed={0.8}
                        enableZoom={true}
                        zoomSpeed={1}
                        maxDistance={750}
                        minDistance={120}
                        mouseButtons={{
                            LEFT: 2,
                            MIDDLE: 0,
                            RIGHT: 0
                        }}
                        touches={{
                            ONE: 1, // 한 손가락 패닝 (TOUCH.PAN)
                            TWO: 2  // 두 손가락 줌 (TOUCH.DOLLY_PAN)
                        }}
                   />
                </Suspense>
            </Canvas>
        </CanvasErrorBoundary>
    );
}
