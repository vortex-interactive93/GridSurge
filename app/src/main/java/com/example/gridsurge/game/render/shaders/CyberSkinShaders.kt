package com.example.gridsurge.game.render.shaders

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

object CyberSkinShaders {

    // Gravitational Lens Ripple for Voidborn Skin (Preserves Original Texture Colors)
    const val VOIDBORN_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uResolution;
            float2 center = float2(0.5, 0.5);
            float2 toCenter = uv - center;
            float dist = length(toCenter);

            // Subtle gravitational distortion ripple matched to per-tile scale
            float distortion = sin(dist * 16.0 - uTime * 3.2) * 0.011 * smoothstep(0.5, 0.05, dist);
            float2 dir = dist > 0.001 ? toCenter / dist : float2(0.0, 0.0);
            float2 distortedUv = uv + dir * distortion;

            half4 color = uContent.eval(distortedUv * uResolution);

            // Gentle inner void pulse preserving dark violet frame
            float pulse = 1.0 + 0.04 * sin(uTime * 2.5);
            color.rgb *= pulse;

            return color;
        }
    """

    // Holographic Dispersion & Prism Split for Hypercube Prism Skin
    const val HYPERCUBE_PRISM_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uResolution;
            float split = 0.008 * sin(uTime * 3.0);

            // Chromatic aberration pass
            half4 rCol = uContent.eval((uv + float2(split, 0.0)) * uResolution);
            half4 gCol = uContent.eval(uv * uResolution);
            half4 bCol = uContent.eval((uv - float2(split, 0.0)) * uResolution);

            half4 finalColor = half4(rCol.r, gCol.g, bCol.b, gCol.a);
            
            // Controlled iridescent shimmer (premultiplied-alpha safe)
            float sheen = sin((uv.x + uv.y) * 12.0 + uTime * 5.0);
            finalColor.rgb += half3(0.0, 0.9, 1.0) * max(0.0, sheen) * 0.14 * finalColor.a;

            return finalColor;
        }
    """

    // 1. SINGULARITY EVENT HORIZON (20,000 ★ Exotic Skin - HD Smooth Accretion Lensing)
    const val SINGULARITY_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;
        uniform float3 uTintColor;
        uniform float uHasTint;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float2 center = float2(0.5, 0.5);
            float2 toCenter = uv - center;
            float dist = length(toCenter);

            // Radial Disk Mask for central accretion disk (stops before outer metallic corners)
            float diskMask = 1.0 - smoothstep(0.32, 0.44, dist);

            // Smooth Obsidian Event Horizon Core Mask (keeps center crisp and clean)
            float horizonMask = smoothstep(0.135, 0.185, dist);

            // Inner Bevel Reflection Mask (0.34..0.48)
            float bezelMask = smoothstep(0.34, 0.42, dist) * (1.0 - smoothstep(0.42, 0.48, dist));

            // Safe direction & tangent vectors
            float2 dir = dist > 0.001 ? toCenter / dist : float2(0.0, 0.0);
            float2 tangent = float2(-dir.y, dir.x);

            // Silky Gravitational Photon Lensing (subtle radial + smooth azimuthal swirl to prevent grain)
            float lensRadial = sin(dist * 10.0 - uTime * 2.6) * 0.008 * diskMask * horizonMask;
            float lensSwirl = cos(dist * 8.0 - uTime * 2.0) * 0.012 * diskMask * horizonMask;
            float2 distortedUv = clamp(uv + dir * lensRadial + tangent * lensSwirl, float2(0.002), float2(0.998));

            half4 color = uContent.eval(distortedUv * uResolution);

            // Core-Only Accretion Disk Tinting (Preserves Outer Metallic Frame & Velvet Black Core)
            half3 activeGlowColor = uHasTint > 0.5 ? half3(uTintColor) : half3(0.0, 0.9, 1.0);
            if (uHasTint > 0.5) {
                float luma = dot(color.rgb, half3(0.299, 0.587, 0.114));
                half3 tintedRing = activeGlowColor * (luma * 1.22);
                float whitePeak = smoothstep(0.76, 0.98, luma);
                half3 finalDiskColor = mix(tintedRing, half3(1.0), whitePeak) * horizonMask;

                color.rgb = mix(color.rgb, finalDiskColor, diskMask);
                color.rgb += activeGlowColor * (0.14 * bezelMask) * color.a;
            }

            // Smooth Rotating Accretion Spiral & Crisp Anti-Aliased Inner Photon Ring
            float angle = atan(toCenter.y, toCenter.x);
            float spiral = 0.5 + 0.5 * sin(angle * 3.0 - uTime * 3.0 + dist * 9.0);
            float ring = smoothstep(0.18, 0.30, dist) * (1.0 - smoothstep(0.36, 0.45, dist));
            float photonRim = exp(-pow((dist - 0.185) * 18.0, 2.0));

            color.rgb += activeGlowColor * (ring * spiral * 0.24 + photonRim * 0.28) * color.a;

            return color;
        }
    """

    // 2. SUPERNOVA PLASMA (25,000 ★ Exotic Skin - Core-Only Plasma Tinting)
    const val SUPERNOVA_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;
        uniform float3 uTintColor;
        uniform float uHasTint;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uResolution;
            float2 center = float2(0.5, 0.5);
            float dist = length(uv - center);

            // Core Mask for central solar orb (dist <= 0.40)
            float orbMask = 1.0 - smoothstep(0.28, 0.40, dist);

            // Inner Bevel Light-Spill Mask (0.34..0.46)
            float bevelMask = smoothstep(0.34, 0.40, dist) * (1.0 - smoothstep(0.40, 0.46, dist));

            // High-Velocity Swirling Solar Corona
            float angle = atan(uv.y - 0.5, uv.x - 0.5);
            float spin = sin(angle * 6.0 + uTime * 5.0 + dist * 12.0);

            // Rotating Plasma Convection Distortion
            float wave = sin(uv.x * 16.0 + uTime * 6.0) * cos(uv.y * 16.0 - uTime * 5.0);
            float plasma = (wave + spin * 0.5) * 0.05 * orbMask;

            float2 distortedUv = uv + float2(plasma, -plasma);
            half4 color = uContent.eval(distortedUv * uResolution);

            // Core-Only Tinting Pass (Preserves Dark Gunmetal Frame)
            if (uHasTint > 0.5) {
                float luma = dot(color.rgb, half3(0.299, 0.587, 0.114));
                half3 tintedPlasma = half3(uTintColor) * (luma * 1.45);
                float whitePeak = smoothstep(0.68, 0.96, luma);
                half3 finalCoreColor = mix(tintedPlasma, half3(1.0), whitePeak);

                // Blend tinted plasma core with original metallic frame
                color.rgb = mix(color.rgb, finalCoreColor, orbMask);
                color.rgb += half3(uTintColor) * (0.18 * bevelMask) * color.a;
            }

            // White-Hot Stellar Flare Core (Center Core Only, Premultiplied Alpha)
            float flare = max(0.0, sin((uv.x + uv.y) * 14.0 + uTime * 6.0)) * orbMask;
            half3 flareColor = uHasTint > 0.5 ? half3(uTintColor) : half3(1.0, 0.55, 0.0);
            color.rgb += flareColor * flare * 0.50 * color.a;

            return color;
        }
    """

    // 3. QUANTUM TESSERACT (30,000 ★ Apex Skin - Core-Only Hypercube Tinting & 4D Sheen)
    const val TESSERACT_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;
        uniform float3 uTintColor;
        uniform float uHasTint;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uResolution;
            float split = 0.024 * sin(uTime * 3.8);

            // 4D Dimensional Chromatic Aberration Split (X & Y offset)
            half4 rCol = uContent.eval((uv + float2(split, split * 0.4)) * uResolution);
            half4 gCol = uContent.eval(uv * uResolution);
            half4 bCol = uContent.eval((uv - float2(split, split * 0.4)) * uResolution);

            half4 color = half4(rCol.r, gCol.g, bCol.b, gCol.a);

            // Square/Box Interior Core Mask (Preserves Outer Metallic Corners)
            float2 centered = abs(uv - float2(0.5, 0.5));
            float boxDist = max(centered.x, centered.y);
            float coreMask = 1.0 - smoothstep(0.36, 0.45, boxDist);

            // Inner Bevel Light-Spill Mask (0.36..0.49)
            float bezelMask = smoothstep(0.36, 0.44, boxDist) * (1.0 - smoothstep(0.44, 0.49, boxDist));

            // Core-Only Tinting Pass (Preserves Dark Gunmetal Frame)
            if (uHasTint > 0.5) {
                float luma = dot(color.rgb, half3(0.299, 0.587, 0.114));
                half3 tintedLattice = half3(uTintColor) * (luma * 1.55);
                float whitePeak = smoothstep(0.62, 0.92, luma);
                half3 finalCoreColor = mix(tintedLattice, half3(1.0), whitePeak);

                // Preserve subtle chromatic edge fringing
                finalCoreColor += half3(rCol.r - bCol.b) * 0.25;

                // Blend tinted hypercube lattice with original metallic frame
                color.rgb = mix(color.rgb, finalCoreColor, coreMask);
                color.rgb += half3(uTintColor) * (0.18 * bezelMask) * color.a;
            } else {
                color.rgb *= 1.35; // Boost untinted base texture
            }

            // Sweeping Iridescent Prism Sheen (Electric Cyan -> Magenta -> Violet)
            float sheenPhase = sin((uv.x + uv.y) * 16.0 + uTime * 5.0);
            half3 prismColor = half3(
                0.5 + 0.5 * sin(uTime * 3.0),
                0.2 + 0.8 * cos(uTime * 2.5),
                1.0
            );
            color.rgb += prismColor * max(0.0, sheenPhase) * 0.38 * coreMask * color.a;

            // Pulsing White-Hot Tesseract Core Glow
            float dist = length(uv - float2(0.5, 0.5));
            float coreGlow = smoothstep(0.35, 0.0, dist) * (0.6 + 0.4 * sin(uTime * 4.0));
            color.rgb += half3(0.9, 0.8, 1.0) * coreGlow * 0.45 * color.a;

            return color;
        }
    """

    // 4. ARMED PULSE NODE REACTOR (8-Conduit Plasma Flow, Counter-Rotating Core & Charge Buildup)
    const val PULSE_NODE_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;
        uniform float uCharge;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uResolution;
            float2 center = float2(0.5, 0.5);
            float2 toCenter = uv - center;
            float dist = length(toCenter);

            // Masks protecting dark octagonal steel frame while energizing conduits and core
            float orbMask = 1.0 - smoothstep(0.11, 0.23, dist);
            float ringMask = smoothstep(0.14, 0.21, dist) * (1.0 - smoothstep(0.32, 0.40, dist));
            float conduitRange = smoothstep(0.14, 0.20, dist) * (1.0 - smoothstep(0.41, 0.48, dist));

            float2 dir = dist > 0.001 ? toCenter / dist : float2(0.0, 0.0);
            float chargeClamped = clamp(uCharge, 0.0, 1.0);

            // Subtle plasma refraction inside core orb only
            float ripple = sin(dist * 24.0 - uTime * (3.6 + 2.4 * chargeClamped)) * 0.011 * orbMask;
            half4 color = uContent.eval((uv + dir * ripple) * uResolution);

            float angle = atan(toCenter.y, toCenter.x);
            float cardinalMask = pow(max(0.0, cos(angle * 4.0)), 6.0) * conduitRange;
            float diagMask = pow(max(0.0, -cos(angle * 4.0)), 6.0) * conduitRange;

            // Inward traveling conduit pulses into central reactor core
            float waveSpeed = 3.6 + 3.2 * chargeClamped;
            float cardinalWave = max(0.0, sin(dist * 26.0 + uTime * waveSpeed));
            float diagWave = max(0.0, sin(dist * 24.0 + uTime * waveSpeed + 1.57));

            // Counter-rotating dual-tone reactor ring harmonics
            float ringHarmonic = 0.5 + 0.5 * sin(angle * 6.0 - uTime * (3.2 + 2.0 * chargeClamped) + dist * 14.0);
            half3 cyanEnergy = half3(0.0, 0.90, 1.0);
            half3 amberEnergy = half3(1.0, 0.68, 0.14);

            float gain = mix(0.22, 0.40, chargeClamped);
            color.rgb += cyanEnergy * (cardinalMask * cardinalWave * (0.28 + 0.16 * chargeClamped)) * color.a;
            color.rgb += mix(amberEnergy, cyanEnergy, 0.35) * (diagMask * diagWave * (0.24 + 0.18 * chargeClamped)) * color.a;
            color.rgb += mix(amberEnergy, cyanEnergy, ringHarmonic) * (ringMask * ringHarmonic * gain) * color.a;

            // Controlled breathing plasma heart (keeps in-match board crispness)
            float corePulse = 0.55 + 0.45 * sin(uTime * (4.0 + 3.0 * chargeClamped));
            color.rgb += mix(cyanEnergy, half3(1.0, 0.96, 0.85), chargeClamped * 0.45) * (orbMask * corePulse * (0.20 + 0.16 * chargeClamped)) * color.a;

            return color;
        }
    """

    const val BOSS_SHIELD_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uPhase;
        uniform float3 uPrimaryColor;
        uniform float3 uAccentColor;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float2 p = (uv - 0.5) * 2.0;
            float dist = length(p);
            if (dist > 1.0) return half4(0.0);

            float2 hexP = p * 7.5;
            float a1 = abs(sin(hexP.x * 1.732 + hexP.y + uTime * 1.2));
            float a2 = abs(sin(hexP.x * 1.732 - hexP.y - uTime * 1.2));
            float a3 = abs(sin(hexP.y * 2.0 + uTime * 0.8));
            float hexLine = 1.0 - smoothstep(0.06, 0.22, min(min(a1, a2), a3));

            float angle = atan(p.y, p.x);
            float sweep = 0.5 + 0.5 * sin(angle * 3.0 - uTime * (3.2 + 2.4 * uPhase) + dist * 6.0);
            float interiorFade = 1.0 - smoothstep(0.88, 1.0, dist);
            float rim = smoothstep(0.72, 0.95, dist) * (1.0 - smoothstep(0.95, 1.0, dist));
            float innerWave = (0.14 + 0.10 * sin(dist * 12.0 - uTime * 4.5)) * interiorFade;

            half3 baseCol = mix(half3(uPrimaryColor), half3(1.0, 0.08, 0.35), uPhase);
            half3 hiCol = mix(half3(uAccentColor), half3(1.0, 0.85, 0.15), uPhase);

            float alpha = clamp(innerWave + hexLine * 0.26 * interiorFade + rim * 0.92 + sweep * 0.10 * interiorFade, 0.0, 0.95);
            half3 rgb = mix(baseCol, hiCol, clamp(rim * 0.85 + hexLine * 0.45 + sweep * 0.25, 0.0, 1.0));
            return half4(rgb * alpha, alpha);
        }
    """

    const val SECTOR_CORE_CRITICAL_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;
        uniform float uIntensity;
        uniform float3 uGlowColor;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = fragCoord / res;
            float wave = sin(uv.y * 22.0 - uTime * 7.0) * 0.012 * uIntensity;
            float2 distortedUv = clamp(float2(uv.x + wave, uv.y), float2(0.0), float2(1.0));

            half4 color = uContent.eval(distortedUv * res);
            float pulse = 0.5 + 0.5 * sin(uTime * 8.5 + length(uv - 0.5) * 10.0);
            float edge = smoothstep(0.28, 0.50, max(abs(uv.x - 0.5), abs(uv.y - 0.5)));

            color.rgb += half3(uGlowColor) * ((0.18 + 0.26 * pulse + edge * 0.32) * uIntensity) * color.a;
            return color;
        }
    """

    const val SECTOR_MAP_NEBULA_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uScroll;
        uniform float3 uPrimaryColor;
        uniform float3 uSecondaryColor;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float2 p = float2(uv.x, uv.y - uScroll * 0.00018);

            float b1 = 0.5 + 0.5 * sin(p.x * 4.2 + p.y * 3.1 + uTime * 0.35 + sin(p.y * 5.0 - uTime * 0.22));
            float b2 = 0.5 + 0.5 * cos(p.x * 3.3 - p.y * 4.6 - uTime * 0.28 + cos(p.x * 4.5 + uTime * 0.18));
            float scan = pow(0.5 + 0.5 * sin((uv.x * 0.65 + uv.y) * 18.0 - uTime * 0.9), 4.0);

            float nebulaMask = smoothstep(0.28, 0.92, b1 * 0.55 + b2 * 0.45);
            half3 rgb = mix(half3(uSecondaryColor), half3(uPrimaryColor), b1) + half3(uPrimaryColor) * (scan * 0.25);
            float alpha = clamp(nebulaMask * 0.20 + scan * 0.05, 0.0, 0.26);
            return half4(rgb * alpha, alpha);
        }
    """

    const val RELIC_BAR_ENERGY_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float3 uAccentColor;
        uniform float uReady;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float flow = 0.5 + 0.5 * sin(uv.x * 16.0 - uTime * (4.0 + 3.0 * uReady) + sin(uv.y * 6.0));
            float band = pow(0.5 + 0.5 * sin(uv.x * 6.0 - uTime * (2.6 + 2.2 * uReady)), 4.0);
            float topSpec = 1.0 - smoothstep(0.0, 0.45, uv.y);

            half3 baseCol = mix(half3(1.0, 0.62, 0.05), half3(uAccentColor), uReady);
            half3 hiCol = mix(half3(1.0, 0.92, 0.45), half3(1.0, 1.0, 1.0), uReady * 0.75);
            half3 rgb = mix(baseCol, hiCol, clamp(flow * 0.40 + band * 0.55 + topSpec * 0.35, 0.0, 1.0));
            return half4(rgb, 1.0);
        }
    """

    const val CHRONO_WARP_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uProgress;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float2 p = (uv - 0.5) * 2.0;
            float dist = length(p);
            if (dist > 1.0) return half4(0.0);

            float angle = atan(p.y, p.x) + (1.0 - dist) * (5.5 + 4.0 * uProgress) - uTime * 4.0;
            float spiral = 0.5 + 0.5 * sin(angle * 4.0 + dist * 12.0 - uTime * 6.0);
            float ripple = 0.5 + 0.5 * sin(dist * 22.0 + uTime * 8.0);
            float ring = smoothstep(0.18, 0.42, dist) * (1.0 - smoothstep(0.76, 1.0, dist));

            half3 cyan = half3(0.0, 0.90, 1.0);
            half3 violet = half3(0.92, 0.50, 0.99);
            half3 rgb = mix(violet, cyan, spiral * 0.7 + ripple * 0.3);
            float alpha = clamp((spiral * 0.42 + ripple * 0.25) * ring * (0.65 + 0.35 * sin(uProgress * 3.14159)), 0.0, 0.85);
            return half4(rgb * alpha, alpha);
        }
    """

    const val SOLAR_BEAM_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uIntensity;
        uniform float uHorizontal;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float along = mix(uv.y, uv.x, uHorizontal);
            float across = abs(mix(uv.x, uv.y, uHorizontal) - 0.5) * 2.0;

            float distFromCenter = abs(along - 0.5) * 2.0;
            float turb1 = 0.5 + 0.5 * sin(distFromCenter * 24.0 - uTime * 14.0 + sin(across * 8.0 + uTime * 6.0));
            float turb2 = 0.5 + 0.5 * cos(along * 18.0 + across * 10.0 - uTime * 9.0);
            float coreMask = 1.0 - smoothstep(0.05, 0.52, across);
            float edgeFade = 1.0 - smoothstep(0.45, 1.0, across);

            half3 orange = half3(1.0, 0.42, 0.0);
            half3 gold = half3(1.0, 0.88, 0.12);
            half3 whiteHot = half3(1.0, 0.98, 0.88);
            half3 rgb = mix(orange, gold, turb1 * 0.65 + turb2 * 0.35);
            rgb = mix(rgb, whiteHot, clamp(coreMask * (0.65 + 0.35 * turb1), 0.0, 1.0));

            float alpha = clamp(edgeFade * (0.35 + 0.55 * turb1 + coreMask * 0.45) * uIntensity, 0.0, 0.95);
            return half4(rgb * alpha, alpha);
        }
    """

    const val ABYSSAL_NOVA_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uProgress;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float2 p = (uv - 0.5) * 2.0;
            float dist = length(p);
            if (dist > 1.0) return half4(0.0);

            float angle = atan(p.y, p.x);
            float jag = 0.055 * sin(angle * 8.0 + uTime * 7.5) + 0.032 * cos(angle * 16.0 - uTime * 5.5);
            float ringPos = clamp(0.18 + uProgress * 0.72 + jag, 0.0, 0.98);
            float shockBand = exp(-pow((dist - ringPos) / 0.11, 2.0));
            float innerVoid = exp(-pow((dist - max(0.0, ringPos - 0.14)) / 0.09, 2.0)) * (1.0 - smoothstep(0.30, 0.50, uProgress));
            float corona = (0.5 + 0.5 * sin(dist * 22.0 - uTime * 11.0 + angle * 4.0)) * (1.0 - smoothstep(0.65, 1.0, dist));

            half3 crimson = half3(1.0, 0.0, 0.34);
            half3 violet = half3(0.62, 0.22, 1.0);
            half3 hotCore = half3(1.0, 0.88, 0.96);

            half3 rgb = mix(violet, crimson, clamp(corona * 0.75 + shockBand * 0.35, 0.0, 1.0));
            rgb = mix(rgb, hotCore, clamp(pow(shockBand, 1.8) * 0.78, 0.0, 1.0));
            rgb *= (1.0 - innerVoid * 0.55);

            float fadeOut = 1.0 - smoothstep(0.55, 1.0, uProgress);
            float alpha = clamp((shockBand * 0.88 + corona * 0.28 + innerVoid * 0.25) * fadeOut, 0.0, 0.95);
            return half4(rgb * alpha, alpha);
        }
    """

    const val RELIC_WARP_BLOCK_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = fragCoord / res;
            float2 center = float2(0.5, 0.5);
            float2 d = uv - center;
            float dist = length(d);

            // Subtle rotational vortex swirl focused toward core while preserving crisp rim icon
            float swirlMask = smoothstep(0.46, 0.06, dist);
            float twist = sin(uTime * 3.2) * 0.14 * swirlMask + 0.10 * swirlMask * cos(dist * 14.0 - uTime * 5.0);
            float s = sin(twist);
            float c = cos(twist);
            float2 rotatedD = float2(d.x * c - d.y * s, d.x * s + d.y * c);

            float2 dir = dist > 0.001 ? d / dist : float2(0.0, 0.0);
            float ripple = sin(dist * 18.0 - uTime * 5.2) * 0.009 * swirlMask;
            float2 sampleUv = clamp(center + rotatedD + dir * ripple, float2(0.0), float2(1.0));

            half4 col = uContent.eval(sampleUv * res);

            float angle = atan(d.y, d.x);
            float orbitWave = 0.5 + 0.5 * sin(angle * 2.0 - uTime * 4.5);
            float rimMask = smoothstep(0.30, 0.48, dist);
            float centerShimmer = (1.0 - smoothstep(0.0, 0.28, dist)) * (0.5 + 0.5 * sin(uTime * 5.5));

            half3 cyan = half3(0.0, 0.90, 1.0);
            half3 violet = half3(0.92, 0.50, 0.99);
            half3 aura = mix(cyan, violet, orbitWave);

            col.rgb += aura * (rimMask * 0.28 + centerShimmer * 0.18) * col.a;
            return col;
        }
    """

    const val RELIC_SOLAR_BLOCK_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = fragCoord / res;
            float2 center = float2(0.5, 0.5);
            float2 d = uv - center;
            float dist = length(d);

            float2 dir = dist > 0.001 ? d / dist : float2(0.0, 0.0);
            float heat = sin(dist * 16.0 - uTime * 4.8) * 0.007 * (1.0 - smoothstep(0.10, 0.46, dist));
            float2 sampleUv = clamp(uv + dir * heat, float2(0.0), float2(1.0));

            half4 col = uContent.eval(sampleUv * res);

            float corePulse = (1.0 - smoothstep(0.0, 0.34, dist)) * (0.5 + 0.5 * sin(uTime * 5.0));
            // Periodic diagonal lens-flare glint sweeping across the crosshair housing
            float sweepPhase = fract(uTime * 0.42) * 2.6 - 0.8;
            float diag = (uv.x + uv.y) * 0.5;
            float glint = exp(-pow((diag - sweepPhase) / 0.10, 2.0));

            half3 moltenGold = half3(1.0, 0.84, 0.08);
            half3 solarOrange = half3(1.0, 0.43, 0.0);
            half3 coreWhite = half3(1.0, 0.96, 0.78);

            col.rgb += mix(solarOrange, moltenGold, corePulse) * (0.24 * corePulse) * col.a;
            col.rgb += coreWhite * (glint * 0.28) * col.a;
            return col;
        }
    """

    const val RELIC_NOVA_BLOCK_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = fragCoord / res;
            float2 center = float2(0.5, 0.5);
            float2 d = uv - center;
            float dist = length(d);

            float angle = atan(d.y, d.x);
            float2 dir = dist > 0.001 ? d / dist : float2(0.0, 0.0);
            float tremor = sin(dist * 20.0 - uTime * 6.0 + angle * 4.0) * 0.008 * smoothstep(0.45, 0.08, dist);
            float2 sampleUv = clamp(uv + dir * tremor, float2(0.0), float2(1.0));

            half4 col = uContent.eval(sampleUv * res);

            // 8-ray void fracture veins pulsing outward from the abyssal core
            float vein = pow(0.5 + 0.5 * cos(angle * 8.0 + sin(dist * 10.0 - uTime * 4.0)), 3.0);
            float radialPulse = 0.5 + 0.5 * sin(dist * 14.0 - uTime * 6.2);
            float rimAura = smoothstep(0.28, 0.49, dist) * (0.6 + 0.4 * sin(uTime * 4.5));

            half3 crimson = half3(1.0, 0.0, 0.34);
            half3 violet = half3(0.70, 0.53, 1.0);

            col.rgb += crimson * (vein * radialPulse * 0.28 * (1.0 - smoothstep(0.35, 0.50, dist))) * col.a;
            col.rgb += violet * (rimAura * 0.26) * col.a;
            return col;
        }
    """

    const val GLITCH_CATALYST_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform shader uContent;
        uniform float3 uTintColor;
        uniform float uInstability;
        uniform float uStunned;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = fragCoord / res;

            // Glitch distortion only when active (stunned cells freeze cleanly in cryo stasis)
            float activeMotion = (1.0 - uStunned);
            float slice = floor(uv.y * 10.0);
            float tearGate = step(0.85, fract(sin(slice * 19.3 + floor(uTime * 8.0) * 7.1) * 43758.5453));
            float tearShift = (tearGate - 0.15) * 0.015 * uInstability * activeMotion;
            float rgbSplit = 0.008 * uInstability * activeMotion;

            half4 rCol = uContent.eval(clamp(float2(uv.x + tearShift + rgbSplit, uv.y), float2(0.0), float2(1.0)) * res);
            half4 gCol = uContent.eval(clamp(float2(uv.x + tearShift, uv.y), float2(0.0), float2(1.0)) * res);
            half4 bCol = uContent.eval(clamp(float2(uv.x + tearShift - rgbSplit, uv.y), float2(0.0), float2(1.0)) * res);

            half4 col = half4(rCol.r, gCol.g, bCol.b, gCol.a);
            float dist = length(uv - 0.5);
            float edgeGlow = smoothstep(0.24, 0.49, max(abs(uv.x - 0.5), abs(uv.y - 0.5)));

            if (uStunned >= 0.5) {
                // Native cryo-cyan bevel stasis shimmer + smooth diagonal frost glint sweep
                float sweepPhase = fract(uTime * 0.55) * 2.6 - 0.8;
                float diag = (uv.x + uv.y) * 0.5;
                float glint = exp(-pow((diag - sweepPhase) / 0.11, 2.0));
                float frostPulse = 0.5 + 0.5 * sin(uTime * 3.0);

                half3 cryoCyan = half3(0.0, 0.90, 1.0);
                half3 iceWhite = half3(0.80, 0.98, 1.0);
                col.rgb += cryoCyan * (edgeGlow * (0.34 + 0.16 * frostPulse)) * col.a;
                col.rgb += iceWhite * (glint * 0.24) * col.a;
            } else {
                // Variant-reactive core breathing pulse & rim shimmer preserving artwork details
                float pulse = 0.5 + 0.5 * sin(uTime * (3.2 + 5.0 * uInstability) - dist * 10.0);
                float coreMask = 1.0 - smoothstep(0.05, 0.42, dist);
                col.rgb += half3(uTintColor) * ((0.12 + 0.22 * pulse * coreMask + edgeGlow * 0.26) * max(0.35, uInstability)) * col.a;
            }
            return col;
        }
    """

    const val GLITCH_PURITY_BAR_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float3 uColor;
        uniform float uCritical;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float speed = 3.2 + 5.5 * uCritical;
            float wave = 0.5 + 0.5 * sin(uv.x * 18.0 - uTime * speed + sin(uv.y * 5.0));
            float pulse = pow(0.5 + 0.5 * sin(uv.x * 7.0 - uTime * (speed * 0.7)), 3.0);
            float topGloss = 1.0 - smoothstep(0.0, 0.48, uv.y);

            half3 baseCol = half3(uColor);
            half3 hotCol = mix(half3(1.0, 1.0, 1.0), half3(1.0, 0.45, 0.65), uCritical * 0.45);
            half3 rgb = mix(baseCol, hotCol, clamp(wave * 0.30 + pulse * 0.45 + topGloss * 0.28, 0.0, 1.0));
            return half4(rgb, 1.0);
        }
    """

    const val GLITCH_MODAL_NEBULA_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float3 uPrimaryColor;
        uniform float3 uSecondaryColor;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float b1 = 0.5 + 0.5 * sin(uv.x * 4.5 + uv.y * 3.4 + uTime * 0.45);
            float b2 = 0.5 + 0.5 * cos(uv.x * 3.2 - uv.y * 4.8 - uTime * 0.35);
            float scanline = pow(0.5 + 0.5 * sin(uv.y * 42.0 - uTime * 1.8), 3.0);

            float mask = smoothstep(0.32, 0.92, b1 * 0.55 + b2 * 0.45);
            half3 rgb = mix(half3(uSecondaryColor), half3(uPrimaryColor), b1) + half3(uPrimaryColor) * (scanline * 0.16);
            float alpha = clamp(mask * 0.15 + scanline * 0.04, 0.0, 0.20);
            return half4(rgb * alpha, alpha);
        }
    """

    const val BLITZ_FEVER_BAR_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uFeverActive;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float speed = mix(2.8, 6.5, uFeverActive);
            float stream1 = 0.5 + 0.5 * sin(uv.x * 20.0 - uTime * speed + sin(uv.y * 6.0));
            float stream2 = pow(0.5 + 0.5 * sin(uv.x * 9.0 - uTime * (speed * 0.85)), 4.0);
            float topGloss = 1.0 - smoothstep(0.0, 0.45, uv.y);

            half3 chargeBase = mix(half3(0.0, 0.82, 1.0), half3(0.83, 0.0, 0.98), uv.x);
            half3 feverBase = mix(half3(1.0, 0.09, 0.28), half3(1.0, 0.84, 0.0), 0.5 + 0.5 * sin(uv.x * 8.0 - uTime * 5.0));
            half3 baseCol = mix(chargeBase, feverBase, uFeverActive);
            half3 hotHighlight = mix(half3(0.75, 0.95, 1.0), half3(1.0, 0.96, 0.72), uFeverActive);

            float energy = clamp(stream1 * 0.28 + stream2 * 0.52 + topGloss * 0.30, 0.0, 1.0);
            half3 rgb = mix(baseCol, hotHighlight, energy);
            return half4(rgb, 1.0);
        }
    """

    const val BLITZ_SPEED_NEBULA_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float3 uPrimaryColor;
        uniform float3 uSecondaryColor;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float diag = uv.x * 0.75 - uv.y * 0.65;
            float streak1 = pow(0.5 + 0.5 * sin(diag * 18.0 - uTime * 2.2), 4.0);
            float streak2 = pow(0.5 + 0.5 * sin(diag * 11.0 + uv.x * 3.0 - uTime * 1.4), 3.0);
            float radial = 1.0 - smoothstep(0.15, 0.95, length(uv - float2(0.5, 0.38)));

            half3 rgb = mix(half3(uSecondaryColor), half3(uPrimaryColor), clamp(streak1 * 0.65 + radial * 0.45, 0.0, 1.0));
            float alpha = clamp(radial * 0.12 + streak1 * 0.06 + streak2 * 0.04, 0.0, 0.22);
            return half4(rgb * alpha, alpha);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createVoidbornEffect(width: Float, height: Float, timeSec: Float): RenderEffect {
        val shader = RuntimeShader(VOIDBORN_AGSL).apply {
            setFloatUniform("uResolution", width, height)
            setFloatUniform("uTime", timeSec)
        }
        return RenderEffect.createRuntimeShaderEffect(shader, "uContent")
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createPrismEffect(width: Float, height: Float, timeSec: Float): RenderEffect {
        val shader = RuntimeShader(HYPERCUBE_PRISM_AGSL).apply {
            setFloatUniform("uResolution", width, height)
            setFloatUniform("uTime", timeSec)
        }
        return RenderEffect.createRuntimeShaderEffect(shader, "uContent")
    }
}
