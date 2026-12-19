package com.example.gridsurge.game.render.shaders

/**
 * Hardware-accelerated Android 13+ (API 33+) AGSL RuntimeShaders for high-impact,
 * resolution-independent line clear beams and radial explosions.
 */
object AgslVfxShaders {

    /**
     * Multi-style AGSL Line Clear Beam Shader.
     * Styles selected by uStyle:
     *   0.0 -> PLASMA_RAIL: Turbulent plasma rail + chromatic RGB edge split + racing energy pulses
     *   1.0 -> PRISMATIC_SLASH: Razor-sharp spectral rainbow blade + sweeping katana flash
     *   2.0 -> TESLA_ARC: Dual crackling high-voltage electric filaments + ionized corona
     *   3.0 -> SINGULARITY_RIFT: Compressed dark gravitational slit + blazing dual accretion edges
     */
    const val LINE_CLEAR_BEAM_AGSL = """
        uniform float2 uResolution;
        uniform float uProgress;
        uniform float uTime;
        uniform float4 uColorA;
        uniform float4 uColorB;
        uniform float uStyle;
        uniform float uHorizontal;
        uniform float uIntensity;

        float hash11(float p) {
            p = fract(p * 0.1031);
            p *= p + 33.33;
            p *= p + p;
            return fract(p);
        }

        float noise1D(float x) {
            float i = floor(x);
            float f = fract(x);
            float u = f * f * (3.0 - 2.0 * f);
            return mix(hash11(i), hash11(i + 1.0), u);
        }

        float fbm1D(float x) {
            float v = 0.0;
            float a = 0.5;
            for (int k = 0; k < 3; k++) {
                v += a * noise1D(x);
                x = x * 2.07 + 13.7;
                a *= 0.5;
            }
            return v;
        }

        half3 hsvToRgb(float h, float s, float v) {
            float3 rgb = clamp(abs(fract(h + float3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
            return half3(v * mix(float3(1.0), rgb, s));
        }

        half4 main(float2 fragCoord) {
            float2 safeRes = max(uResolution, float2(2.0, 2.0));
            float2 uv = fragCoord / safeRes;

            float along = uHorizontal > 0.5 ? uv.x : uv.y;
            float across = (uHorizontal > 0.5 ? uv.y : uv.x) * 2.0 - 1.0;
            float absAcross = abs(across);

            // Fast directional sweep head + smooth clean end-cap fade
            float sweepFront = clamp(uProgress * 1.65, 0.0, 1.15);
            float sweepMask = 1.0 - smoothstep(sweepFront - 0.14, sweepFront + 0.04, along);
            float headSpark = exp(-abs(along - min(sweepFront, 0.98)) * 18.0) * step(uProgress, 0.72);
            float edgeCap = smoothstep(0.0, 0.04, along) * (1.0 - smoothstep(0.96, 1.0, along));

            // Global decay envelope (punchy attack, clean exponential tail)
            float attack = smoothstep(0.0, 0.06, uProgress);
            float decay = pow(clamp(1.0 - uProgress, 0.0, 1.0), 0.72);
            float envelope = (0.25 + 0.75 * attack) * decay * (0.45 + 0.55 * sweepMask) * edgeCap;

            // Smooth cross-beam falloff so zero rectangular bounds ever appear
            float outerSoftMask = 1.0 - smoothstep(0.62, 1.0, absAcross);

            half3 colA = half3(uColorA.rgb);
            half3 colB = half3(uColorB.rgb);
            half3 rgb = half3(0.0);
            float alpha = 0.0;

            float intens = clamp(uIntensity, 0.8, 2.2);

            if (uStyle < 0.5) {
                // STYLE 0: PLASMA_RAIL (turbulent plasma + RGB edge split + racing pulses)
                float turb = fbm1D(along * 9.0 - uTime * 7.5 + uProgress * 4.0) - 0.5;
                float warpedAcross = across + turb * 0.22 * decay;
                float dist = abs(warpedAcross);

                float pinch = 0.18 + 0.28 * (1.0 - uProgress);
                float core = exp(-dist * dist * (42.0 / pinch));
                float plasmaBand = exp(-dist * 4.2);

                // Chromatic edge split across beam width
                float redSplit = exp(-abs(warpedAcross - 0.11 * decay) * 7.5);
                float blueSplit = exp(-abs(warpedAcross + 0.11 * decay) * 7.5);

                float pulseWave = 0.65 + 0.35 * sin(along * 26.0 - uTime * 22.0);
                half3 gradientCol = mix(colA, colB, half(clamp(along + 0.15 * sin(uTime * 4.0), 0.0, 1.0)));

                rgb = gradientCol * half(plasmaBand * pulseWave * 1.15 * intens);
                rgb += half3(1.0, 0.22, 0.45) * half(redSplit * 0.42);
                rgb += half3(0.15, 0.88, 1.0) * half(blueSplit * 0.42);
                rgb += half3(1.0) * half((core * 1.35 + headSpark * 0.9 * plasmaBand));
                alpha = clamp((plasmaBand * 0.9 + core + headSpark * 0.4) * envelope * outerSoftMask, 0.0, 1.0);
            } else if (uStyle < 1.5) {
                // STYLE 1: PRISMATIC_SLASH (razor spectral katana cut + dispersion aura)
                float beamWidth = mix(0.06, 0.22, clamp(1.0 - uProgress * 0.85, 0.0, 1.0));
                float bladeCore = exp(-absAcross * absAcross / max(beamWidth * beamWidth * 0.35, 0.002));
                float spectralHalo = exp(-absAcross * 3.6);

                float hueShift = fract(along * 0.75 + across * 0.28 - uTime * 1.2 + uProgress * 0.9);
                half3 rainbow = hsvToRgb(hueShift, 0.92, 1.0);
                half3 baseCol = mix(mix(colA, colB, half(along)), rainbow, half(0.68));

                // Racing oblique slash glint
                float glint = exp(-pow((along - uProgress * 1.25) * 6.5, 2.0));

                rgb = baseCol * half(spectralHalo * (0.95 + 0.65 * glint) * intens);
                rgb += half3(1.0) * half((bladeCore * 1.45 + glint * bladeCore * 0.8 + headSpark * 0.7));
                alpha = clamp((spectralHalo * 0.85 + bladeCore * 1.15) * envelope * outerSoftMask, 0.0, 1.0);
            } else if (uStyle < 2.5) {
                // STYLE 2: TESLA_ARC (dual high-voltage crackling filaments + corona)
                float jag1 = (fbm1D(along * 16.0 + uTime * 18.0) - 0.5) * 0.68;
                float jag2 = (fbm1D(along * 21.0 - uTime * 23.0 + 31.4) - 0.5) * 0.76;

                float d1 = abs(across - jag1 * (0.55 + 0.45 * decay));
                float d2 = abs(across - jag2 * (0.65 + 0.35 * decay));

                float bolt1 = exp(-d1 * 18.0);
                float bolt2 = exp(-d2 * 22.0);
                float corona = exp(-absAcross * 3.8) * 0.65;

                rgb = colA * half((corona + bolt1 * 0.9) * intens);
                rgb += colB * half((bolt2 * 1.05 + corona * 0.4) * intens);
                rgb += half3(0.95, 0.98, 1.0) * half((bolt1 + bolt2) * 0.95 + headSpark * corona);
                alpha = clamp((corona + bolt1 + bolt2) * envelope * outerSoftMask, 0.0, 1.0);
            } else {
                // STYLE 3: SINGULARITY_RIFT (pinching dark slit + blazing accretion borders)
                float ripple = (noise1D(along * 12.0 - uTime * 9.0) - 0.5) * 0.14;
                float dist = abs(across + ripple);
                float riftRadius = mix(0.24, 0.03, smoothstep(0.05, 0.85, uProgress));

                // Dark core void slit surrounded by blazing accretion rings
                float edgeDist = abs(dist - riftRadius);
                float accretion = exp(-edgeDist * 16.0);
                float innerDark = 1.0 - smoothstep(0.0, max(riftRadius * 0.85, 0.015), dist);
                float outerAura = exp(-max(0.0, dist - riftRadius) * 4.4);

                half3 accretionCol = mix(colA, colB, half(0.5 + 0.5 * sin(along * 10.0 - uTime * 8.0)));
                rgb = accretionCol * half((outerAura * 0.85 + accretion * 1.25) * intens);
                rgb += half3(1.0) * half(accretion * 0.95 + headSpark * 0.6);
                rgb *= half(1.0 - innerDark * 0.72 * decay);

                alpha = clamp((outerAura * 0.75 + accretion * 1.15 + innerDark * 0.45) * envelope * outerSoftMask, 0.0, 1.0);
            }

            rgb = clamp(rgb, half3(0.0), half3(1.5));
            return half4(rgb * half(alpha), half(alpha));
        }
    """

    /**
     * Multi-style AGSL Radial Shockwave & Explosion Shader (always drawn in a 1:1 square!).
     * Styles selected by uStyle:
     *   0.0 -> ION_SHOCKWAVE: Expanding neon ring + trailing Mach wave + incandescent flash
     *   1.0 -> SUPERNOVA_FLARE: 8-point solar diffraction burst + turbulent corona ring
     *   2.0 -> VOID_IMPLOSION: Dark lensing core + swirling violet/cyan Hawking radiation ring
     *   3.0 -> QUANTUM_SHATTER: Crisp octagonal geometric wave + prismatic interference facets
     */
    const val RADIAL_BLAST_AGSL = """
        uniform float2 uResolution;
        uniform float uProgress;
        uniform float uTime;
        uniform float4 uColorA;
        uniform float4 uColorB;
        uniform float uStyle;
        uniform float uIntensity;

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float noise2D(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + float2(1.0, 0.0));
            float c = hash21(i + float2(0.0, 1.0));
            float d = hash21(i + float2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        half3 hsvToRgb(float h, float s, float v) {
            float3 rgb = clamp(abs(fract(h + float3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
            return half3(v * mix(float3(1.0), rgb, s));
        }

        half4 main(float2 fragCoord) {
            float minDim = max(min(uResolution.x, uResolution.y), 2.0);
            float2 center = 0.5 * uResolution;
            float2 p = (fragCoord - center) / (0.5 * minDim);

            float r = length(p);
            float angle = atan(p.y, p.x);

            // Hard circular boundary fade before edge of square canvas (zero box seams)
            float circleMask = 1.0 - smoothstep(0.84, 0.99, r);
            if (circleMask <= 0.001) {
                return half4(0.0);
            }

            float pEase = 1.0 - pow(clamp(1.0 - uProgress, 0.0, 1.0), 2.2);
            float fade = pow(clamp(1.0 - uProgress, 0.0, 1.0), 0.85);
            float coreFlash = exp(-r * r * 14.0) * pow(clamp(1.0 - uProgress * 1.45, 0.0, 1.0), 1.5);
            float intens = clamp(uIntensity, 0.8, 2.2);

            half3 colA = half3(uColorA.rgb);
            half3 colB = half3(uColorB.rgb);
            half3 rgb = half3(0.0);
            float alpha = 0.0;

            if (uStyle < 0.5) {
                // STYLE 0: ION_SHOCKWAVE (dual expanding plasma shock rings + radial rays)
                float ringR = 0.08 + pEase * 0.78;
                float ring = exp(-abs(r - ringR) * mix(16.0, 26.0, uProgress));
                float machR = ringR * 0.68;
                float machRing = exp(-abs(r - machR) * 20.0) * 0.65;

                float rays = pow(0.5 + 0.5 * cos(angle * 12.0 + uProgress * 3.0), 4.0)
                    * exp(-r * 2.4) * (1.0 - smoothstep(0.0, 0.75, uProgress));

                half3 mixCol = mix(colA, colB, half(0.5 + 0.5 * sin(angle * 2.0 - uTime * 4.0)));
                rgb = mixCol * half((ring * 1.2 + machRing * 0.9 + rays * 0.8) * intens);
                rgb += half3(1.0) * half((coreFlash * 1.3 + ring * 0.65));
                alpha = clamp((ring + machRing * 0.75 + rays * 0.6 + coreFlash) * fade * circleMask, 0.0, 1.0);
            } else if (uStyle < 1.5) {
                // STYLE 1: SUPERNOVA_FLARE (8-point star spikes + turbulent solar corona)
                float turb = noise2D(float2(cos(angle), sin(angle)) * 3.2 + float2(r * 4.0 - uTime * 3.5)) - 0.5;
                float ringR = 0.06 + pEase * 0.76 + turb * 0.06;
                float corona = exp(-abs(r - ringR) * 18.0);

                float spikeMajor = pow(abs(cos(angle * 2.0)), 14.0) * exp(-r * 2.1);
                float spikeMinor = pow(abs(sin(angle * 2.0)), 18.0) * exp(-r * 2.6) * 0.75;
                float spikes = (spikeMajor + spikeMinor) * (1.0 - smoothstep(0.15, 0.95, uProgress));

                rgb = colA * half((corona * 1.15 + spikes * 1.2) * intens);
                rgb += colB * half((corona * 0.6 + coreFlash * 0.5) * intens);
                rgb += half3(1.0, 0.97, 0.9) * half((coreFlash * 1.45 + spikes * 0.6 + corona * 0.5));
                alpha = clamp((corona + spikes * 0.9 + coreFlash) * fade * circleMask, 0.0, 1.0);
            } else if (uStyle < 2.5) {
                // STYLE 2: VOID_IMPLOSION (gravitational dark center + Hawking swirl ring)
                float swirlAngle = angle + (1.0 / max(r + 0.18, 0.18)) * 0.55 - uTime * 3.0;
                float filaments = pow(0.5 + 0.5 * sin(swirlAngle * 5.0), 3.0);

                float ringR = mix(0.28, 0.84, pEase);
                float hawkingRing = exp(-abs(r - ringR) * 20.0);
                float voidCoreRadius = mix(0.22, 0.04, smoothstep(0.0, 0.75, uProgress));
                float voidMask = 1.0 - smoothstep(voidCoreRadius * 0.6, voidCoreRadius * 1.35, r);
                float horizonGlow = exp(-abs(r - voidCoreRadius) * 24.0);

                half3 auraCol = mix(colB, colA, half(filaments));
                rgb = auraCol * half((hawkingRing * 1.2 + filaments * exp(-r * 2.8) * 0.85 + horizonGlow) * intens);
                rgb += half3(1.0) * half((horizonGlow * 0.85 + hawkingRing * 0.5));
                rgb *= half(1.0 - voidMask * 0.85 * fade);

                alpha = clamp((hawkingRing + horizonGlow * 0.9 + filaments * exp(-r * 2.5) * 0.65 + voidMask * 0.55) * fade * circleMask, 0.0, 1.0);
            } else {
                // STYLE 3: QUANTUM_SHATTER (crisp octagonal shock front + prismatic facets)
                float sector = 0.78539816; // PI / 4 (8-sided octagon)
                float localAngle = angle - sector * floor((angle + sector * 0.5) / sector);
                float polyDist = r * cos(localAngle);

                float waveR = 0.08 + pEase * 0.74;
                float octWave = exp(-abs(polyDist - waveR) * 24.0);
                float innerOct = exp(-abs(polyDist - waveR * 0.62) * 26.0) * 0.7;

                float hue = fract(angle * 0.3183099 + uProgress * 0.85 - r * 0.4);
                half3 prism = hsvToRgb(hue, 0.9, 1.0);
                half3 crystalCol = mix(mix(colA, colB, half(0.5)), prism, half(0.58));

                rgb = crystalCol * half((octWave * 1.25 + innerOct) * intens);
                rgb += half3(1.0) * half((coreFlash * 1.25 + octWave * 0.7));
                alpha = clamp((octWave + innerOct * 0.8 + coreFlash) * fade * circleMask, 0.0, 1.0);
            }

            rgb = clamp(rgb, half3(0.0), half3(1.5));
            return half4(rgb * half(alpha), half(alpha));
        }
    """

    /**
     * Predictive Hover Clear Conduit: Flowing ionized plasma current along armed rows/columns.
     */
    const val PREDICTIVE_CONDUIT_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float4 uColorA;
        uniform float4 uColorB;
        uniform float uHorizontal;
        uniform float uIntensity;

        half4 main(float2 fragCoord) {
            float2 safeRes = max(uResolution, float2(2.0, 2.0));
            float2 uv = fragCoord / safeRes;

            float along = uHorizontal > 0.5 ? uv.x : uv.y;
            float across = (uHorizontal > 0.5 ? uv.y : uv.x) * 2.0 - 1.0;
            float absAcross = abs(across);

            // Soft cross-beam containment + gentle edge cap so zero hard rectangle seams appear
            float edgeFade = smoothstep(0.0, 0.03, along) * (1.0 - smoothstep(0.97, 1.0, along));
            float railMask = 1.0 - smoothstep(0.68, 0.98, absAcross);

            // Marching energy chevrons & opposing plasma waves
            float pulse = 0.72 + 0.28 * sin(uTime * 9.0);
            float chevron = 0.5 + 0.5 * sin((along * 18.0 - absAcross * 1.4 - uTime * 11.0));
            chevron = pow(chevron, 2.2);

            float centerCore = exp(-absAcross * 7.5);
            float railEdge = exp(-abs(absAcross - 0.58) * 14.0);
            float bodyFill = exp(-absAcross * 2.4) * 0.38;

            half3 colA = half3(uColorA.rgb);
            half3 colB = half3(uColorB.rgb);
            half3 flowCol = mix(colA, colB, half(0.5 + 0.5 * sin(along * 8.0 - uTime * 5.0)));

            half3 rgb = flowCol * half((bodyFill + chevron * 0.42 + railEdge * 0.75) * pulse * uIntensity);
            rgb += half3(1.0) * half((centerCore * 0.72 + chevron * centerCore * 0.45) * pulse);

            float alpha = clamp((bodyFill + centerCore * 0.65 + railEdge * 0.7 + chevron * 0.35 * exp(-absAcross * 2.2)) * edgeFade * railMask, 0.0, 0.92);
            return half4(clamp(rgb, half3(0.0), half3(1.4)) * half(alpha), half(alpha));
        }
    """

    /**
     * Reactive Board Floor Shockwave Ripple radiating across the 8x8 grid sockets.
     */
    const val BOARD_RIPPLE_AGSL = """
        uniform float2 uResolution;
        uniform float2 uCenter;
        uniform float uProgress;
        uniform float4 uColor;
        uniform float uIntensity;

        half4 main(float2 fragCoord) {
            float2 safeRes = max(uResolution, float2(2.0, 2.0));
            float2 uv = fragCoord / safeRes;
            float maxDim = max(safeRes.x, safeRes.y);
            float2 rel = (fragCoord - uCenter) / maxDim;
            float dist = length(rel);

            // Fade near board border so no hard edges appear
            float boardEdge = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
            float borderMask = smoothstep(0.0, 0.08, boardEdge);

            float eased = 1.0 - pow(clamp(1.0 - uProgress, 0.0, 1.0), 2.1);
            float waveR = 0.04 + eased * 0.78;
            float wave = exp(-abs(dist - waveR) * 28.0);
            float echoWave = exp(-abs(dist - waveR * 0.64) * 34.0) * 0.55;

            // Subtle cyber grid interference highlight illuminated ONLY by the passing wave
            float2 gridUv = fract(uv * 8.0) - 0.5;
            float cellEdge = smoothstep(0.32, 0.47, max(abs(gridUv.x), abs(gridUv.y)));

            float fade = pow(clamp(1.0 - uProgress, 0.0, 1.0), 0.9);
            float energy = (wave + echoWave) * (0.45 + 0.95 * cellEdge) * fade * borderMask * clamp(uIntensity, 0.6, 2.0);

            half3 col = half3(uColor.rgb);
            half3 rgb = col * half(energy * 1.1) + half3(1.0) * half(wave * cellEdge * fade * 0.55);
            float alpha = clamp(energy * 0.72, 0.0, 0.85);
            return half4(clamp(rgb, half3(0.0), half3(1.2)) * half(alpha), half(alpha));
        }
    """

    /**
     * Liquid-Energy Overdrive Chassis Border using rounded-box SDF (zero interior fill).
     */
    const val OVERDRIVE_CHASSIS_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float4 uColorA;
        uniform float4 uColorB;
        uniform float uIntensity;
        uniform float uCornerRadius;
        uniform float uPadPx;

        float sdRoundBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        half4 main(float2 fragCoord) {
            float2 safeRes = max(uResolution, float2(10.0, 10.0));
            float2 halfRes = safeRes * 0.5;
            float2 p = fragCoord - halfRes;
            float pad = max(uPadPx, 6.0);
            float2 boxHalf = max(halfRes - float2(pad), float2(4.0));
            float d = sdRoundBox(p, boxHalf, max(uCornerRadius, 4.0));
            float normD = d / pad;

            // Keep interior cleanly unshaded; isolate plasma energy to the frame perimeter
            float rimCore = exp(-abs(normD) * 5.2);
            float outerAura = exp(-max(0.0, normD) * 2.4) * step(-0.25, normD);
            float innerBleed = exp(-max(0.0, -normD) * 5.6) * step(normD, 0.0);

            float perimeterAngle = atan(p.y, p.x);
            float flowA = 0.5 + 0.5 * sin(perimeterAngle * 6.0 - uTime * (4.0 + 3.0 * uIntensity));
            float flowB = 0.5 + 0.5 * cos(perimeterAngle * 10.0 + uTime * 6.5);

            half3 colA = half3(uColorA.rgb);
            half3 colB = half3(uColorB.rgb);
            half3 currentCol = mix(colA, colB, half(flowA));

            float pulse = 0.8 + 0.25 * flowB;
            half3 rgb = currentCol * half((rimCore * 1.2 + outerAura * 0.85 + innerBleed * 0.45) * pulse * (0.75 + 0.5 * uIntensity));
            rgb += half3(1.0) * half(exp(-abs(normD) * 11.0) * (0.7 + 0.3 * flowB));

            float alpha = clamp((rimCore * 0.95 + outerAura * 0.58 + innerBleed * 0.35) * (0.65 + 0.35 * uIntensity), 0.0, 0.95);
            // Smooth outer bound fade so padded rect border never shows
            float minEdge = min(min(fragCoord.x, safeRes.x - fragCoord.x), min(fragCoord.y, safeRes.y - fragCoord.y));
            alpha *= smoothstep(0.0, max(pad * 0.45, 3.0), minEdge);

            return half4(clamp(rgb, half3(0.0), half3(1.4)) * half(alpha), half(alpha));
        }
    """

    /**
     * Subtle Holographic Foil Sheen + Micro-Scanline Rim for Hub Mode Cards.
     */
    const val HUB_HOLO_CARD_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float4 uAccentColor;

        half4 main(float2 fragCoord) {
            float2 safeRes = max(uResolution, float2(4.0, 4.0));
            float2 uv = fragCoord / safeRes;

            float diag = uv.x * 0.72 + uv.y * 0.42;
            float sweepPos = fract(uTime * 0.16) * 1.6 - 0.3;
            float sweep = exp(-pow((diag - sweepPos) * 7.0, 2.0));

            // Fine cyber micro-scanlines
            float scan = 0.5 + 0.5 * sin(fragCoord.y * 0.85 - uTime * 3.2);
            float topRim = exp(-uv.y * 14.0) * 0.45;
            float bottomRim = exp(-(1.0 - uv.y) * 14.0) * 0.32;

            half3 accent = half3(uAccentColor.rgb);
            half3 prism = mix(accent, half3(0.75, 0.95, 1.0), half(0.35));

            half3 rgb = prism * half(sweep * 0.22 + (topRim + bottomRim) * (0.65 + 0.35 * sin(uTime * 2.2)));
            rgb += accent * half(scan * 0.025);

            float alpha = clamp(sweep * 0.18 + topRim * 0.22 + bottomRim * 0.16 + scan * 0.03, 0.0, 0.32);
            return half4(rgb * half(alpha), half(alpha));
        }
    """

    /**
     * Full-screen deep cyber backdrop with slow drifting dual-color nebula clouds & soft perspective grid.
     */
    const val UI_CYBER_BACKDROP_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float4 uColorA;
        uniform float4 uColorB;

        half4 main(float2 fragCoord) {
            float2 safeRes = max(uResolution, float2(4.0, 4.0));
            float2 uv = fragCoord / safeRes;

            // Deep dark-space void base
            half3 base = half3(0.015, 0.026, 0.062);
            half3 colA = half3(uColorA.rgb);
            half3 colB = half3(uColorB.rgb);

            // Slow drifting nebula bloom anchors
            float2 centerA = float2(0.28 + 0.14 * sin(uTime * 0.18), 0.22 + 0.09 * cos(uTime * 0.14));
            float2 centerB = float2(0.75 + 0.13 * cos(uTime * 0.15), 0.78 + 0.10 * sin(uTime * 0.21));
            float glowA = exp(-dot(uv - centerA, uv - centerA) * 5.2) * 0.18;
            float glowB = exp(-dot(uv - centerB, uv - centerB) * 4.8) * 0.16;

            // Subtle tactical grid fading smoothly near center so text stays razor-sharp
            float gridStep = 84.0;
            float gx = abs(fract(fragCoord.x / gridStep) - 0.5);
            float gy = abs(fract(fragCoord.y / gridStep) - 0.5);
            float lineMask = smoothstep(0.475, 0.495, max(gx, gy));
            float vignetteMask = 0.25 + 0.75 * smoothstep(0.0, 0.55, abs(uv.x - 0.5) + abs(uv.y - 0.5));

            half3 rgb = base + colA * half(glowA) + colB * half(glowB);
            rgb += mix(colA, colB, half(uv.y)) * half(lineMask * 0.055 * vignetteMask);

            // Gentle top & bottom ambient telemetry haze
            float edgeAura = exp(-uv.y * 8.0) * 0.12 + exp(-(1.0 - uv.y) * 9.0) * 0.08;
            rgb += colA * half(edgeAura);

            return half4(clamp(rgb, half3(0.0), half3(1.0)), half(1.0));
        }
    """

    /**
     * Rounded-SDF Flowing Plasma Border for Compose UI Cards & Dialogs (transparent interior).
     */
    const val UI_PLASMA_BORDER_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float4 uColorA;
        uniform float4 uColorB;
        uniform float uStrokePx;
        uniform float uCornerRadiusPx;

        float sdRoundBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        half4 main(float2 fragCoord) {
            float2 safeRes = max(uResolution, float2(8.0, 8.0));
            float2 halfRes = safeRes * 0.5;
            float stroke = clamp(uStrokePx, 1.5, 16.0);
            float2 boxHalf = max(halfRes - float2(stroke * 0.65), float2(2.0));
            float radius = clamp(uCornerRadiusPx, 2.0, min(boxHalf.x, boxHalf.y));
            float2 p = fragCoord - halfRes;
            float d = sdRoundBox(p, boxHalf, radius);

            // Isolate glow strictly to the perimeter rim
            float rimCore = exp(-abs(d) / max(stroke * 0.42, 0.8));
            float rimHalo = exp(-abs(d) / max(stroke * 1.35, 1.6)) * 0.45;
            float angle = atan(p.y, p.x);

            float flow = 0.5 + 0.5 * sin(angle * 3.0 - uTime * 3.2);
            float sparkA = pow(max(0.0, sin(angle + uTime * 2.6)), 12.0);
            float sparkB = pow(max(0.0, sin(angle + 3.14159 + uTime * 2.6)), 12.0);

            half3 col = mix(half3(uColorA.rgb), half3(uColorB.rgb), half(flow));
            half3 rgb = col * half(rimCore + rimHalo) + half3(1.0) * half((sparkA + sparkB) * rimCore * 0.9);
            float alpha = clamp((rimCore * 0.9 + rimHalo * 0.6) * (0.72 + 0.28 * flow), 0.0, 1.0);
            return half4(clamp(rgb, half3(0.0), half3(1.3)) * half(alpha), half(alpha));
        }
    """

    /**
     * Diagonal Holographic Light Sweep + Energy Sheen for Primary CyberActionButton CTAs.
     */
    const val UI_CTA_SWEEP_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float4 uPrimaryColor;

        half4 main(float2 fragCoord) {
            float2 safeRes = max(uResolution, float2(4.0, 4.0));
            float2 uv = fragCoord / safeRes;

            float sweepPos = fract(uTime * 0.42) * 2.2 - 0.6;
            float diag = uv.x * 1.15 - uv.y * 0.35;
            float streak = exp(-pow((diag - sweepPos) * 7.5, 2.0));
            float fineStreak = exp(-pow((diag - (sweepPos - 0.14)) * 16.0, 2.0)) * 0.55;

            // Top chamfer edge specular glint
            float topSpecular = exp(-uv.y * 12.0) * 0.35;
            float energyWave = 0.5 + 0.5 * sin(uv.x * 10.0 - uTime * 4.5);

            half3 primary = half3(uPrimaryColor.rgb);
            half3 sheenCol = mix(primary, half3(1.0), half(0.75));
            half3 rgb = sheenCol * half(streak * 0.55 + fineStreak * 0.45 + topSpecular * energyWave);
            float alpha = clamp(streak * 0.38 + fineStreak * 0.28 + topSpecular * 0.22, 0.0, 0.55);

            return half4(clamp(rgb, half3(0.0), half3(1.2)) * half(alpha), half(alpha));
        }
    """
}
