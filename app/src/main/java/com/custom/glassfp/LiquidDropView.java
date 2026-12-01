package com.custom.glassfp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class LiquidDropView extends View {

    public static final int MODE_COMBO = 0;
    public static final int MODE_FULLSCREEN = 1;
    public static final int MODE_RIPPLE = 2;
    public static final int MODE_PRISM = 3;
    public static final int MODE_FIRE = 4;
    public static final int MODE_WIND = 5;
    public static final int MODE_GRAVITY = 6;
    public static final int MODE_LIGHTNING = 7;
    public static final int MODE_EMOJI = 8;
    public static final int MODE_SPRING = 9;
    public static final int MODE_FROST = 10;

    public static final int EMOJI_TRAIL_FAN = 0;
    public static final int EMOJI_TRAIL_VORTEX = 1;
    public static final int EMOJI_TRAIL_RISE = 2;

    public static final int ICON_NONE = 0;
    public static final int ICON_SYMBOL = 1;
    public static final int ICON_GIF = 2;

    public static final String DEFAULT_EMOJI_SET = "👻 ✨ ✦ 💫 🫧";

    private static class EmojiParticle {
        String glyph;
        float angleRad;
        float speedMult;
        float sizeMult;
        float spinSpeed;
        float startSpin;
        float wobbleFreq;
        float wobbleAmp;
        float delay;
        float xOffsetRatio;
    }

    private static final String SHADER_SOURCE =
        "uniform shader uBg;\n" +
        "uniform float uHasBg;\n" +
        "uniform float2 uResolution;\n" +
        "uniform float2 uScreenOffset;\n" +
        "uniform float2 uCenter;\n" +
        "uniform float uStartRadius;\n" +
        "uniform float uLocalMaxRadius;\n" +
        "uniform float uScreenMaxRadius;\n" +
        "uniform float uProgress;\n" +
        "uniform float uMode;\n" +
        "\n" +
        "float hash21(float2 p) {\n" +
        "    p = fract(p * float2(123.34, 456.21));\n" +
        "    p += dot(p, p + 45.32);\n" +
        "    return fract(p.x * p.y);\n" +
        "}\n" +
        "\n" +
        "float vnoise(float2 p) {\n" +
        "    float2 i = floor(p);\n" +
        "    float2 f = fract(p);\n" +
        "    f = f * f * (3.0 - 2.0 * f);\n" +
        "    float a = hash21(i);\n" +
        "    float b = hash21(i + float2(1.0, 0.0));\n" +
        "    float c = hash21(i + float2(0.0, 1.0));\n" +
        "    float d = hash21(i + float2(1.0, 1.0));\n" +
        "    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);\n" +
        "}\n" +
        "\n" +
        "float fbm(float2 p) {\n" +
        "    float v = 0.0;\n" +
        "    float a = 0.5;\n" +
        "    for (int i = 0; i < 3; i++) {\n" +
        "        v += a * vnoise(p);\n" +
        "        p *= 2.07;\n" +
        "        a *= 0.5;\n" +
        "    }\n" +
        "    return v;\n" +
        "}\n" +
        "\n" +
        "half4 sampleBg(float2 localCoord, float2 shift) {\n" +
        "    if (uHasBg > 0.5) {\n" +
        "        return uBg.eval(localCoord + uScreenOffset + shift);\n" +
        "    }\n" +
        "    float2 uv = (localCoord + shift) / max(uResolution, float2(1.0));\n" +
        "    float3 base = mix(float3(0.06, 0.10, 0.15), float3(0.14, 0.24, 0.34), uv.y);\n" +
        "    return half4(base, 1.0);\n" +
        "}\n" +
        "\n" +
        "half4 main(float2 fragCoord) {\n" +
        "    if (uProgress <= 0.001 || uProgress >= 0.999) {\n" +
        "        return half4(0.0);\n" +
        "    }\n" +
        "\n" +
        "    float2 delta = fragCoord - uCenter;\n" +
        "    float dist = length(delta);\n" +
        "    float2 dir = dist > 0.001 ? (delta / dist) : float2(0.0, -1.0);\n" +
        "    float2 tangent = float2(-dir.y, dir.x);\n" +
        "    float2 lightDir = normalize(float2(-0.5, -0.86));\n" +
        "    float lightAlign = 0.55 + 0.45 * dot(dir, lightDir);\n" +
        "    float spread = 1.0 - pow(1.0 - uProgress, 2.5);\n" +
        "\n" +
        "    // РЕЖИМ 4: ВРАЩАЮЩЕЕСЯ ПЛАМЯ ВОКРУГ СКАНЕРА\n" +
        "    if (uMode > 3.5 && uMode < 4.5) {\n" +
        "        float spin = uProgress * 11.5;\n" +
        "        float angle = atan(delta.y, delta.x);\n" +
        "        float orbitR = mix(uStartRadius * 0.72, uLocalMaxRadius * 0.88, spread);\n" +
        "\n" +
        "        float spiralAngle = angle - spin + (dist / max(uStartRadius, 1.0)) * 1.45;\n" +
        "        float lobes = sin(spiralAngle * 3.0) * 0.5 + 0.5;\n" +
        "        float turb = fbm(float2(spiralAngle * 2.4, dist * 0.045 - uProgress * 10.0));\n" +
        "        float sparks = vnoise(float2(angle * 14.0 - spin * 1.6, dist * 0.09 - uProgress * 16.0));\n" +
        "\n" +
        "        float flameReach = (lobes * 0.55 + turb * 0.65 - 0.35) * uStartRadius * 0.65;\n" +
        "        float flameThick = mix(uStartRadius * 0.52, uStartRadius * 0.38, spread);\n" +
        "        float dFlame = (dist - flameReach) - orbitR;\n" +
        "\n" +
        "        float ringCore = exp(-(dFlame * dFlame) / max(flameThick * flameThick * 0.32, 1.0));\n" +
        "        float flameBody = clamp(ringCore * (0.45 + 0.85 * lobes) * (0.5 + 0.8 * turb), 0.0, 1.35);\n" +
        "        float sparkDots = smoothstep(0.78, 0.96, sparks) * smoothstep(flameThick * 2.2, 0.0, abs(dFlame)) * 0.85;\n" +
        "\n" +
        "        float edgeCut = 1.0 - smoothstep(uLocalMaxRadius * 0.85, uLocalMaxRadius * 1.12, dist);\n" +
        "        float fade = smoothstep(0.0, 0.06, uProgress) * (1.0 - smoothstep(0.55, 1.0, uProgress)) * edgeCut;\n" +
        "        float intensity = clamp((flameBody + sparkDots) * fade, 0.0, 1.0);\n" +
        "        if (intensity <= 0.003) return half4(0.0);\n" +
        "\n" +
        "        float2 heatShift = (tangent * 18.0 + dir * 14.0 * (turb - 0.5)) * intensity;\n" +
        "        float3 bg = sampleBg(fragCoord, heatShift).rgb;\n" +
        "\n" +
        "        float3 colRed = float3(0.95, 0.18, 0.03);\n" +
        "        float3 colOrange = float3(1.0, 0.52, 0.08);\n" +
        "        float3 colWhiteHot = float3(1.0, 0.94, 0.72);\n" +
        "\n" +
        "        float heat = clamp(flameBody * 1.1 + sparkDots * 0.6, 0.0, 1.0);\n" +
        "        float3 fireCol = mix(colRed, colOrange, smoothstep(0.15, 0.55, heat));\n" +
        "        fireCol = mix(fireCol, colWhiteHot, smoothstep(0.58, 0.95, heat));\n" +
        "\n" +
        "        float3 outCol = bg * (1.0 - intensity * 0.35) + fireCol * (intensity * 1.25);\n" +
        "        float outAlpha = clamp(intensity * 1.15, 0.0, 1.0);\n" +
        "        return half4(outCol * outAlpha, outAlpha);\n" +
        "    }\n" +
        "\n" +
        "    float field = 0.0;\n" +
        "    float2 uvShift = float2(0.0);\n" +
        "    float disp = 0.0;\n" +
        "    float3 glowTint = float3(0.92, 0.97, 1.0);\n" +
        "    float highlightBoost = 0.0;\n" +
        "    float darkenFactor = 1.0;\n" +
        "    float activeLimit = uLocalMaxRadius;\n" +
        "\n" +
        "    if (uMode < 0.5) {\n" +
        "        float frontRadius = mix(uStartRadius * 0.65, uLocalMaxRadius, spread);\n" +
        "        float bandWidth = mix(uStartRadius * 1.2, uLocalMaxRadius * 0.62, spread);\n" +
        "        float centerFill = 1.0 - smoothstep(0.04, 0.34, uProgress);\n" +
        "        float distFromFront = dist - frontRadius;\n" +
        "\n" +
        "        float waveEnv = exp(-(distFromFront * distFromFront) / max(bandWidth * bandWidth * 0.34, 1.0));\n" +
        "        float dropEnv = smoothstep(frontRadius * 1.1, frontRadius * 0.1, dist) * centerFill;\n" +
        "\n" +
        "        float pRing = clamp((uProgress - 0.06) * 1.07, 0.0, 1.0);\n" +
        "        float spreadRing = 1.0 - pow(1.0 - pRing, 2.3);\n" +
        "        float ringRadius = mix(uStartRadius * 0.75, uLocalMaxRadius * 0.88, spreadRing);\n" +
        "        float ringWidth = mix(uStartRadius * 0.72, uStartRadius * 0.56, spreadRing);\n" +
        "        float dRing = dist - ringRadius;\n" +
        "        float ringEnv = exp(-(dRing * dRing) / max(ringWidth * ringWidth * 0.34, 1.0)) * smoothstep(0.0, 0.12, uProgress);\n" +
        "\n" +
        "        field = clamp(max(max(waveEnv * 0.85, dropEnv), ringEnv), 0.0, 1.0);\n" +
        "        float waveSlope = -(distFromFront / max(bandWidth, 1.0)) * waveEnv;\n" +
        "        float dropSlope = (dist / max(frontRadius, 1.0)) * dropEnv;\n" +
        "        float ringSlope = -(dRing / max(ringWidth, 1.0)) * ringEnv;\n" +
        "        float totalSlope = mix(waveSlope, dropSlope * 0.85, centerFill) * 0.75 + ringSlope * 0.95;\n" +
        "\n" +
        "        uvShift = -dir * totalSlope * mix(uStartRadius * 1.85, uStartRadius * 2.45, spread);\n" +
        "        disp = abs(totalSlope) * 3.8;\n" +
        "        highlightBoost = (pow(max(0.0, ringEnv), 2.6) * 0.34 + pow(max(0.0, waveEnv), 3.2) * 0.16) * lightAlign;\n" +
        "\n" +
        "    } else if (uMode < 1.5) {\n" +
        "        activeLimit = uScreenMaxRadius;\n" +
        "        float spreadFull = 1.0 - pow(1.0 - uProgress, 2.6);\n" +
        "        float frontRadius = mix(uStartRadius * 0.65, uScreenMaxRadius, spreadFull);\n" +
        "        float bandWidth = mix(uStartRadius * 1.25, uScreenMaxRadius * 0.45, spreadFull);\n" +
        "        float centerFill = 1.0 - smoothstep(0.05, 0.35, uProgress);\n" +
        "        float distFromFront = dist - frontRadius;\n" +
        "\n" +
        "        float waveEnv = exp(-(distFromFront * distFromFront) / max(bandWidth * bandWidth * 0.34, 1.0));\n" +
        "        float dropEnv = smoothstep(frontRadius * 1.15, frontRadius * 0.15, dist) * centerFill;\n" +
        "        field = clamp(max(waveEnv, dropEnv), 0.0, 1.0);\n" +
        "\n" +
        "        float waveSlope = -(distFromFront / max(bandWidth, 1.0)) * waveEnv;\n" +
        "        float dropSlope = (dist / max(frontRadius, 1.0)) * dropEnv;\n" +
        "        float totalSlope = mix(waveSlope, dropSlope * 0.85, centerFill);\n" +
        "\n" +
        "        uvShift = -dir * totalSlope * mix(uStartRadius * 1.65, uStartRadius * 2.4, spreadFull);\n" +
        "        disp = abs(totalSlope) * 3.6;\n" +
        "        highlightBoost = (pow(max(0.0, waveEnv), 3.2) * 0.22 * lightAlign) + (smoothstep(frontRadius * 0.7, 0.0, dist) * centerFill * 0.12);\n" +
        "\n" +
        "    } else if (uMode < 2.5) {\n" +
        "        float spreadRip = 1.0 - pow(1.0 - uProgress, 2.1);\n" +
        "        float leadRadius = mix(uStartRadius * 0.6, uLocalMaxRadius * 0.95, spreadRip);\n" +
        "        float bandSpan = uStartRadius * 1.65;\n" +
        "        float rel = leadRadius - dist;\n" +
        "\n" +
        "        if (rel > -uStartRadius * 0.45 && rel < bandSpan) {\n" +
        "            float phase = (rel / bandSpan) * 18.84955;\n" +
        "            float damping = exp(-max(0.0, rel) / (bandSpan * 0.55)) * smoothstep(-uStartRadius * 0.45, 0.0, rel);\n" +
        "            float waveH = cos(phase) * damping;\n" +
        "            float waveSlope = sin(phase) * damping;\n" +
        "\n" +
        "            field = clamp(abs(waveH) * 1.35 + damping * 0.35, 0.0, 1.0);\n" +
        "            uvShift = -dir * waveSlope * (uStartRadius * 1.35);\n" +
        "            disp = abs(waveSlope) * 3.2;\n" +
        "            highlightBoost = max(0.0, waveH) * 0.28 * lightAlign;\n" +
        "        }\n" +
        "\n" +
        "    } else if (uMode < 3.5) {\n" +
        "        float angle = atan(delta.y, delta.x) + uProgress * 0.75;\n" +
        "        float sector = 0.785398;\n" +
        "        float localAngle = mod(angle + sector * 0.5, sector) - sector * 0.5;\n" +
        "        float polyDist = dist * cos(localAngle);\n" +
        "\n" +
        "        float prismR = mix(uStartRadius * 0.6, uLocalMaxRadius * 0.88, spread);\n" +
        "        float prismW = mix(uStartRadius * 0.9, uStartRadius * 0.7, spread);\n" +
        "        float dPrism = polyDist - prismR;\n" +
        "\n" +
        "        float ringEnv = exp(-(dPrism * dPrism) / max(prismW * prismW * 0.35, 1.0));\n" +
        "        float coreEnv = smoothstep(prismR * 0.95, 0.0, polyDist) * (1.0 - smoothstep(0.05, 0.4, uProgress));\n" +
        "        field = clamp(max(ringEnv, coreEnv), 0.0, 1.0);\n" +
        "\n" +
        "        float facetAngle = angle - localAngle;\n" +
        "        float2 facetNormal = float2(cos(facetAngle), sin(facetAngle));\n" +
        "        float slope = -(dPrism / max(prismW, 1.0)) * ringEnv + (polyDist / max(prismR, 1.0)) * coreEnv * 0.6;\n" +
        "\n" +
        "        uvShift = -facetNormal * slope * (uStartRadius * 2.1);\n" +
        "        disp = abs(slope) * 4.5;\n" +
        "        float rib = smoothstep(0.08, 0.0, abs(localAngle)) * field * 0.25;\n" +
        "        highlightBoost = (pow(max(0.0, ringEnv), 2.5) * 0.26 + rib) * lightAlign;\n" +
        "\n" +
        "    } else if (uMode < 5.5) {\n" +
        "        float windR = mix(uStartRadius * 0.65, uLocalMaxRadius * 0.94, spread);\n" +
        "        float windW = mix(uStartRadius * 1.15, uStartRadius * 0.85, spread);\n" +
        "        float dWind = dist - windR;\n" +
        "        float windEnv = exp(-(dWind * dWind) / max(windW * windW * 0.35, 1.0));\n" +
        "\n" +
        "        float angle = atan(delta.y, delta.x);\n" +
        "        float spiral = sin(angle * 3.0 - dist * 0.025 + uProgress * 12.0) * 0.5 + 0.5;\n" +
        "        float streak = smoothstep(0.35, 0.95, spiral) * windEnv;\n" +
        "\n" +
        "        field = clamp(windEnv * 0.85 + streak * 0.25, 0.0, 1.0);\n" +
        "        float swirlPower = windEnv * (1.0 - uProgress * 0.35) * (uStartRadius * 1.95);\n" +
        "        float radialPush = -(dWind / max(windW, 1.0)) * windEnv * (uStartRadius * 0.9);\n" +
        "        uvShift = tangent * swirlPower - dir * radialPush;\n" +
        "        disp = windEnv * 2.5;\n" +
        "\n" +
        "        glowTint = float3(0.84, 0.96, 1.0);\n" +
        "        highlightBoost = (streak * 0.28 + pow(windEnv, 3.0) * 0.14) * lightAlign;\n" +
        "\n" +
        "    } else if (uMode < 6.5) {\n" +
        "        float holeR = mix(uStartRadius * 0.45, uLocalMaxRadius * 0.82, spread);\n" +
        "        float ringW = uStartRadius * 0.75;\n" +
        "        float dHole = dist - holeR;\n" +
        "        float horizonEnv = exp(-(dHole * dHole) / max(ringW * ringW * 0.32, 1.0));\n" +
        "        float wellEnv = smoothstep(holeR * 1.1, 0.0, dist) * (1.0 - smoothstep(0.15, 0.55, uProgress));\n" +
        "\n" +
        "        field = clamp(max(horizonEnv, wellEnv), 0.0, 1.0);\n" +
        "        float pinch = wellEnv * (uStartRadius * 1.85);\n" +
        "        float ringBend = -(dHole / max(ringW, 1.0)) * horizonEnv * (uStartRadius * 2.2);\n" +
        "        uvShift = dir * pinch - dir * ringBend + tangent * wellEnv * (uStartRadius * 0.6);\n" +
        "        disp = field * 5.0;\n" +
        "\n" +
        "        darkenFactor = 1.0 - smoothstep(holeR * 0.55, 0.0, dist) * wellEnv * 0.45;\n" +
        "        glowTint = float3(0.75, 0.88, 1.0);\n" +
        "        highlightBoost = pow(max(0.0, horizonEnv), 2.8) * 0.42 * lightAlign;\n" +
        "\n" +
        "    } else if (uMode < 7.5) {\n" +
        "        float boltR = mix(uStartRadius * 0.65, uLocalMaxRadius * 0.90, spread);\n" +
        "        float angle = atan(delta.y, delta.x);\n" +
        "        float nA = vnoise(float2(angle * 11.0, uProgress * 22.0));\n" +
        "        float nB = vnoise(float2(angle * 24.0 + 7.0, dist * 0.05 - uProgress * 30.0));\n" +
        "        float jagged = (nA - 0.5) * uStartRadius * 0.45;\n" +
        "\n" +
        "        float boltW = mix(uStartRadius * 0.72, uStartRadius * 0.50, spread);\n" +
        "        float dBolt = (dist + jagged) - boltR;\n" +
        "        float boltEnv = exp(-(dBolt * dBolt) / max(boltW * boltW * 0.30, 1.0));\n" +
        "\n" +
        "        float arc = smoothstep(0.14, 0.0, abs(dBolt / max(boltW, 1.0))) * smoothstep(0.45, 0.85, nB);\n" +
        "        field = clamp(boltEnv + arc * 0.5, 0.0, 1.0);\n" +
        "\n" +
        "        float slope = -(dBolt / max(boltW, 1.0)) * boltEnv;\n" +
        "        uvShift = -dir * slope * (uStartRadius * 1.9) + tangent * (nA - 0.5) * 28.0 * boltEnv;\n" +
        "        disp = (boltEnv + arc) * 5.5;\n" +
        "        glowTint = float3(0.78, 0.93, 1.0);\n" +
        "        highlightBoost = (arc * 0.75 + pow(boltEnv, 3.0) * 0.25);\n" +
        "\n" +
        "    } else if (uMode < 8.5) {\n" +
        "        // 8: ЭМОДЗИ-ВЗРЫВ\n" +
        "        float ringR = mix(uStartRadius * 0.55, uLocalMaxRadius * 0.92, spread);\n" +
        "        float ringW = mix(uStartRadius * 0.95, uStartRadius * 0.65, spread);\n" +
        "        float dRing = dist - ringR;\n" +
        "        float waveEnv = exp(-(dRing * dRing) / max(ringW * ringW * 0.35, 1.0));\n" +
        "        float burstCore = smoothstep(ringR * 0.95, 0.0, dist) * (1.0 - smoothstep(0.05, 0.38, uProgress));\n" +
        "        field = clamp(max(waveEnv * 0.75, burstCore * 0.85), 0.0, 1.0);\n" +
        "\n" +
        "        float slope = -(dRing / max(ringW, 1.0)) * waveEnv + (dist / max(ringR, 1.0)) * burstCore * 0.5;\n" +
        "        uvShift = -dir * slope * (uStartRadius * 1.45);\n" +
        "        disp = abs(slope) * 2.8;\n" +
        "        glowTint = float3(0.95, 0.98, 1.0);\n" +
        "        highlightBoost = pow(max(0.0, waveEnv), 2.8) * 0.26 * lightAlign;\n" +
        "\n" +
        "    } else if (uMode < 9.5) {\n" +
        "        // 9: ПРУЖИНА (Упругий перелёт + затухающие колебания кольца)\n" +
        "        float springEnv = (1.0 - exp(-uProgress * 6.5)) * (1.0 + 0.28 * sin(uProgress * 18.84955) * exp(-uProgress * 3.4));\n" +
        "        float springR = mix(uStartRadius * 0.62, uLocalMaxRadius * 0.88, clamp(springEnv, 0.0, 1.25));\n" +
        "        float springW = mix(uStartRadius * 0.78, uStartRadius * 0.52, spread);\n" +
        "        float dSpring = dist - springR;\n" +
        "\n" +
        "        float ringEnv = exp(-(dSpring * dSpring) / max(springW * springW * 0.34, 1.0));\n" +
        "        float bounceWave = sin(uProgress * 18.84955) * exp(-uProgress * 3.4);\n" +
        "        field = clamp(ringEnv * (1.0 + abs(bounceWave) * 0.25), 0.0, 1.0);\n" +
        "\n" +
        "        float slope = -(dSpring / max(springW, 1.0)) * ringEnv;\n" +
        "        uvShift = -dir * slope * (uStartRadius * 2.15);\n" +
        "        disp = abs(slope) * 4.0;\n" +
        "        glowTint = float3(0.86, 0.95, 1.0);\n" +
        "        highlightBoost = pow(max(0.0, ringEnv), 2.6) * (0.32 + abs(bounceWave) * 0.2) * lightAlign;\n" +
        "\n" +
        "    } else {\n" +
        "        // 10: ИНЕЙ (Холодное ледяное преломление с кристаллической рябью и морозным бликом)\n" +
        "        float frostR = mix(uStartRadius * 0.60, uLocalMaxRadius * 0.90, spread);\n" +
        "        float angle = atan(delta.y, delta.x);\n" +
        "        float crystal = vnoise(float2(angle * 16.0, dist * 0.06)) * 0.6 + vnoise(float2(angle * 32.0, dist * 0.12)) * 0.4;\n" +
        "        float frostW = mix(uStartRadius * 0.95, uStartRadius * 0.70, spread);\n" +
        "        float dFrost = (dist + (crystal - 0.5) * uStartRadius * 0.25) - frostR;\n" +
        "\n" +
        "        float ringEnv = exp(-(dFrost * dFrost) / max(frostW * frostW * 0.36, 1.0));\n" +
        "        float mistCore = smoothstep(frostR * 0.9, 0.0, dist) * (1.0 - smoothstep(0.04, 0.42, uProgress)) * 0.65;\n" +
        "        field = clamp(max(ringEnv, mistCore), 0.0, 1.0);\n" +
        "\n" +
        "        float slope = -(dFrost / max(frostW, 1.0)) * ringEnv + (dist / max(frostR, 1.0)) * mistCore * 0.4;\n" +
        "        uvShift = -dir * slope * (uStartRadius * 1.65) + tangent * (crystal - 0.5) * 14.0 * ringEnv;\n" +
        "        disp = ringEnv * 3.4;\n" +
        "        glowTint = float3(0.76, 0.94, 1.0);\n" +
        "        highlightBoost = (pow(max(0.0, ringEnv), 2.5) * 0.36 + smoothstep(0.65, 0.95, crystal) * ringEnv * 0.25) * lightAlign;\n" +
        "    }\n" +
        "\n" +
        "    float edgeSafety = (uMode > 0.5 && uMode < 1.5)\n" +
        "        ? 1.0\n" +
        "        : (1.0 - smoothstep(activeLimit * 0.82, activeLimit * 1.08, dist));\n" +
        "\n" +
        "    float solidMask = smoothstep(0.03, 0.28, field) * edgeSafety;\n" +
        "    float fadeIn = smoothstep(0.0, 0.04, uProgress);\n" +
        "    float fadeOut = 1.0 - smoothstep(0.45, 1.0, uProgress);\n" +
        "    float alpha = solidMask * fadeIn * fadeOut;\n" +
        "\n" +
        "    if (alpha <= 0.002) return half4(0.0);\n" +
        "\n" +
        "    float rCol = sampleBg(fragCoord, uvShift - dir * disp).r;\n" +
        "    float gCol = sampleBg(fragCoord, uvShift).g;\n" +
        "    float bCol = sampleBg(fragCoord, uvShift + dir * disp).b;\n" +
        "    float3 glassCol = float3(rCol, gCol, bCol) * darkenFactor;\n" +
        "\n" +
        "    glassCol = glassCol * 1.04 + glowTint * highlightBoost;\n" +
        "\n" +
        "    return half4(glassCol * alpha, alpha);\n" +
        "}";

    private final RuntimeShader shader;
    private final Paint paint;
    private final Paint symbolBgPaint;
    private final Paint gifBgPaint;
    private final Paint iconBorderPaint;
    private final Paint iconTextPaint;
    private final Paint emojiParticlePaint;
    private final Paint emojiHaloPaint;
    private final Path clipPath = new Path();

    private float centerX;
    private float centerY;
    private float startRadius;
    private float localMaxRadius;
    private float touchRadius;
    private float iconDiameter = 260f;
    private float offsetX = 0f;
    private float offsetY = 0f;
    private boolean hasBg = false;
    private int animMode = MODE_EMOJI;
    private int emojiTrail = EMOJI_TRAIL_FAN;

    private String emojiBurstRaw = DEFAULT_EMOJI_SET;
    private final List<EmojiParticle> emojiParticles = new ArrayList<>();

    private int iconType = ICON_NONE;
    private String customSymbol = "👻";
    private Drawable customDrawable;
    private boolean hideIdleIconDuringTouch = false;
    private boolean isPreviewMode = false;

    private float idleRevealAlpha = 1f;
    private float touchPopScale = 1f;
    private ValueAnimator revealAnimator;
    private ValueAnimator popAnimator;

    
    private float animSpeedMultiplier = 1.0f;
    public void setAnimSpeedMultiplier(float mult) { this.animSpeedMultiplier = Math.max(0.5f, Math.min(2.5f, mult)); }
    public float getAnimSpeedMultiplier() { return animSpeedMultiplier; }
private boolean animActive = false;
    private long animStartNs = 0L;
    private Runnable onAnimEnd;

    public LiquidDropView(Context context) {
        super(context);
        shader = new RuntimeShader(SHADER_SOURCE);
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(shader);

        symbolBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        symbolBgPaint.setStyle(Paint.Style.FILL);

        gifBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gifBgPaint.setStyle(Paint.Style.FILL);
        gifBgPaint.setColor(0xFF0E1117);

        iconBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        iconBorderPaint.setStyle(Paint.Style.STROKE);
        iconBorderPaint.setStrokeWidth(2.5f);

        iconTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        iconTextPaint.setTextAlign(Paint.Align.CENTER);

        emojiParticlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        emojiParticlePaint.setTextAlign(Paint.Align.CENTER);

        emojiHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        emojiHaloPaint.setStyle(Paint.Style.FILL);

        refreshThemeColors();
        setEmojiBurstSet(DEFAULT_EMOJI_SET);
    }

    public void setEmojiTrail(int trail) {
        this.emojiTrail = trail;
        invalidate();
    }

    public void setEmojiBurstSet(String rawSet) {
        if (rawSet == null || rawSet.trim().isEmpty()) {
            rawSet = DEFAULT_EMOJI_SET;
        }
        this.emojiBurstRaw = rawSet.trim();

        List<String> glyphs = new ArrayList<>();
        String[] spaceTokens = this.emojiBurstRaw.split("\\s+");
        for (String token : spaceTokens) {
            if (token.isEmpty()) continue;
            int idx = 0;
            while (idx < token.length()) {
                int cp = token.codePointAt(idx);
                int charCount = Character.charCount(cp);
                if ((cp == 0xFE0F || cp == 0x200D) && !glyphs.isEmpty()) {
                    String prev = glyphs.remove(glyphs.size() - 1);
                    glyphs.add(prev + token.substring(idx, idx + charCount));
                } else {
                    glyphs.add(token.substring(idx, idx + charCount));
                }
                idx += charCount;
            }
        }
        if (glyphs.isEmpty()) {
            glyphs.add("👻");
            glyphs.add("✨");
        }

        emojiParticles.clear();
        Random rnd = new Random(this.emojiBurstRaw.hashCode());
        int count = 18;
        for (int i = 0; i < count; i++) {
            EmojiParticle p = new EmojiParticle();
            p.glyph = glyphs.get(i % glyphs.size());
            float baseAngle = (float) ((2.0 * Math.PI * i) / count);
            p.angleRad = baseAngle + (rnd.nextFloat() - 0.5f) * 0.28f;
            p.speedMult = (i % 2 == 0) ? (0.85f + rnd.nextFloat() * 0.25f) : (0.50f + rnd.nextFloat() * 0.25f);
            p.sizeMult = 0.24f + rnd.nextFloat() * 0.16f;
            p.spinSpeed = (rnd.nextFloat() - 0.5f) * 140f;
            p.startSpin = (rnd.nextFloat() - 0.5f) * 40f;
            p.wobbleFreq = 5f + rnd.nextFloat() * 5f;
            p.wobbleAmp = 6f + rnd.nextFloat() * 10f;
            p.delay = (i % 3) * 0.035f;
            p.xOffsetRatio = (rnd.nextFloat() - 0.5f) * 2.1f;
            emojiParticles.add(p);
        }
        invalidate();
    }

    public void refreshThemeColors() {
        int nightMask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean isDark = (nightMask == Configuration.UI_MODE_NIGHT_YES);
        if (isDark) {
            symbolBgPaint.setColor(0xFF141820);
            iconTextPaint.setColor(Color.parseColor("#F5F7FA"));
            iconBorderPaint.setColor(0x36FFFFFF);
        } else {
            symbolBgPaint.setColor(0xFFF2F5FA);
            iconTextPaint.setColor(Color.parseColor("#111318"));
            iconBorderPaint.setColor(0x28000000);
        }
        invalidate();
    }

    public void scheduleDelayedReveal(long delayMs) {
        cancelRevealAnimation();
        if (iconType == ICON_NONE || isPreviewMode) {
            idleRevealAlpha = 1f;
            touchPopScale = 1f;
            invalidate();
            return;
        }
        idleRevealAlpha = 0f;
        touchPopScale = 1f;
        invalidate();

        revealAnimator = ValueAnimator.ofFloat(0f, 1f);
        revealAnimator.setStartDelay(Math.max(0L, Math.round(delayMs / animSpeedMultiplier)));
        revealAnimator.setDuration(Math.max(60L, Math.round(600L / animSpeedMultiplier)));
        revealAnimator.setInterpolator(new DecelerateInterpolator());
        revealAnimator.addUpdateListener(anim -> {
            idleRevealAlpha = (float) anim.getAnimatedValue();
            invalidate();
        });
        revealAnimator.start();
    }

    public void cancelRevealAnimation() {
        if (revealAnimator != null) {
            revealAnimator.cancel();
            revealAnimator = null;
        }
        if (popAnimator != null) {
            popAnimator.cancel();
            popAnimator = null;
        }
    }

    public void setPreviewMode(boolean preview) {
        this.isPreviewMode = preview;
        if (preview) {
            idleRevealAlpha = 1f;
            touchPopScale = 1f;
        }
    }

    public void setAnimMode(int mode) {
        this.animMode = mode;
    }

    public void setCustomIcon(int type, String symbol, File gifOrImageFile) {
        this.iconType = type;
        if (symbol != null && !symbol.isEmpty()) {
            this.customSymbol = symbol;
        }
        if (customDrawable instanceof AnimatedImageDrawable) {
            ((AnimatedImageDrawable) customDrawable).stop();
        }
        customDrawable = null;

        if (type == ICON_GIF && gifOrImageFile != null && gifOrImageFile.exists()) {
            try {
                ImageDecoder.Source src = ImageDecoder.createSource(gifOrImageFile);
                Drawable d = ImageDecoder.decodeDrawable(src);
                d.setCallback(new Drawable.Callback() {
                    @Override public void invalidateDrawable(Drawable who) { invalidate(); }
                    @Override public void scheduleDrawable(Drawable who, Runnable what, long when) { postDelayed(what, when - android.os.SystemClock.uptimeMillis()); }
                    @Override public void unscheduleDrawable(Drawable who, Runnable what) { removeCallbacks(what); }
                });
                if (d instanceof AnimatedImageDrawable) {
                    ((AnimatedImageDrawable) d).start();
                }
                customDrawable = d;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        invalidate();
    }

    public void resetIdleIcon() {
        hideIdleIconDuringTouch = false;
        idleRevealAlpha = 1f;
        touchPopScale = 1f;
        if (customDrawable instanceof AnimatedImageDrawable) {
            ((AnimatedImageDrawable) customDrawable).start();
        }
        invalidate();
    }

    public void setBackground(Bitmap bmp, int screenW, int screenH, float offX, float offY) {
        this.offsetX = offX;
        this.offsetY = offY;
        if (bmp == null || bmp.isRecycled() || screenW <= 0 || screenH <= 0) return;
        BitmapShader bgShader = new BitmapShader(bmp, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
        Matrix m = new Matrix();
        float scale = Math.max((float) screenW / bmp.getWidth(), (float) screenH / bmp.getHeight());
        float dx = (screenW - bmp.getWidth() * scale) * 0.5f;
        float dy = (screenH - bmp.getHeight() * scale) * 0.5f;
        m.setScale(scale, scale);
        m.postTranslate(dx, dy);
        bgShader.setLocalMatrix(m);
        shader.setInputShader("uBg", bgShader);
        hasBg = true;
    }

    public void setGeometry(float cx, float cy, float dia) {
        setGeometry(cx, cy, dia, dia);
    }

    public void setGeometry(float cx, float cy, float iconDia, float effectDia) {
        this.centerX = cx;
        this.centerY = cy;
        this.iconDiameter = iconDia;
        this.touchRadius = Math.max(iconDia, effectDia) * 0.52f;
        this.startRadius = effectDia * 0.52f;
        this.localMaxRadius = effectDia * 1.68f;
        invalidate();
    }

    public boolean isRunning() {
        return animActive;
    }

    public void triggerDrop(Runnable onEnd) {
        cancelRevealAnimation();
        animActive = true;
        animStartNs = System.nanoTime();
        onAnimEnd = onEnd;

        if (!isPreviewMode && iconType != ICON_NONE) {
            popAnimator = ValueAnimator.ofFloat(1f, 1.38f);
            popAnimator.setDuration(Math.max(35L, Math.round(120L / animSpeedMultiplier)));
            popAnimator.setInterpolator(new DecelerateInterpolator());
            popAnimator.addUpdateListener(anim -> {
                float t = anim.getAnimatedFraction();
                touchPopScale = (float) anim.getAnimatedValue();
                idleRevealAlpha = Math.max(0f, 1f - t);
                invalidate();
            });
            popAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    hideIdleIconDuringTouch = true;
                    idleRevealAlpha = 0f;
                    invalidate();
                }
            });
            popAnimator.start();
        } else if (!isPreviewMode) {
            hideIdleIconDuringTouch = true;
        }
        invalidate();
    }

    public void onUnlockTransition() {
        if (!animActive) {
            animActive = true;
            animStartNs = System.nanoTime();
        }
        hideIdleIconDuringTouch = true;
        idleRevealAlpha = 0f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // 1. Значок или GIF в покое (масштабируется по iconDiameter)
        if (iconType != ICON_NONE && !hideIdleIconDuringTouch && idleRevealAlpha > 0.01f) {
            float iconR = iconDiameter * 0.45f * touchPopScale;
            int alphaByte = Math.min(255, Math.max(0, Math.round(idleRevealAlpha * 255f)));

            Paint activeBg = (iconType == ICON_GIF) ? gifBgPaint : symbolBgPaint;
            int prevBgAlpha = activeBg.getAlpha();
            int prevBorderAlpha = iconBorderPaint.getAlpha();

            activeBg.setAlpha(alphaByte);
            iconBorderPaint.setAlpha((prevBorderAlpha * alphaByte) / 255);

            canvas.drawCircle(centerX, centerY, iconR, activeBg);
            canvas.drawCircle(centerX, centerY, iconR, iconBorderPaint);

            activeBg.setAlpha(prevBgAlpha);
            iconBorderPaint.setAlpha(prevBorderAlpha);

            if (iconType == ICON_SYMBOL) {
                int prevTextAlpha = iconTextPaint.getAlpha();
                iconTextPaint.setAlpha(alphaByte);
                iconTextPaint.setTextSize(iconR * 1.18f);
                Paint.FontMetrics fm = iconTextPaint.getFontMetrics();
                float textY = centerY - (fm.ascent + fm.descent) * 0.5f;
                canvas.drawText(customSymbol, centerX, textY, iconTextPaint);
                iconTextPaint.setAlpha(prevTextAlpha);
            } else if (iconType == ICON_GIF && customDrawable != null) {
                int half = Math.round(iconR * 0.96f);
                int cxInt = Math.round(centerX);
                int cyInt = Math.round(centerY);
                canvas.save();
                clipPath.reset();
                clipPath.addCircle(centerX, centerY, iconR * 0.97f, Path.Direction.CW);
                canvas.clipPath(clipPath);
                customDrawable.setAlpha(alphaByte);
                customDrawable.setBounds(cxInt - half, cyInt - half, cxInt + half, cyInt + half);
                customDrawable.draw(canvas);
                canvas.restore();
            }
        }

        // 2. Шейдерная волна разблокировки (масштабируется по effectDiameter)
        if (!animActive) return;

        if (!hasBg) {
            Bitmap dummy = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
            dummy.eraseColor(0xFF101C28);
            shader.setInputShader("uBg", new BitmapShader(dummy, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            shader.setFloatUniform("uHasBg", 0f);
            hasBg = true;
        } else {
            shader.setFloatUniform("uHasBg", 1f);
        }

        float baseDurationNs = (animMode == MODE_FULLSCREEN) ? 1_150_000_000f : 1_050_000_000f;
        float durationNs = baseDurationNs / Math.max(0.2f, animSpeedMultiplier);
        float progress = (System.nanoTime() - animStartNs) / durationNs;
        if (progress >= 1f) {
            animActive = false;
            hideIdleIconDuringTouch = false;
            touchPopScale = 1f;
            if (onAnimEnd != null) {
                Runnable cb = onAnimEnd;
                onAnimEnd = null;
                post(cb);
            }
            invalidate();
            return;
        }

        float maxDistX = Math.max(centerX, w - centerX);
        float maxDistY = Math.max(centerY, h - centerY);
        float screenMaxRadius = (float) Math.hypot(maxDistX, maxDistY) * 1.05f;

        shader.setFloatUniform("uResolution", (float) w, (float) h);
        shader.setFloatUniform("uScreenOffset", offsetX, offsetY);
        shader.setFloatUniform("uCenter", centerX, centerY);
        shader.setFloatUniform("uStartRadius", startRadius);
        shader.setFloatUniform("uLocalMaxRadius", localMaxRadius);
        shader.setFloatUniform("uScreenMaxRadius", screenMaxRadius);
        shader.setFloatUniform("uProgress", progress);
        shader.setFloatUniform("uMode", (float) animMode);

        canvas.drawRect(0f, 0f, (float) w, (float) h, paint);

        if (animMode == MODE_EMOJI) {
            drawEmojiBurstParticles(canvas, progress);
        }

        postInvalidateOnAnimation();
    }

    private void drawEmojiBurstParticles(Canvas canvas, float progress) {
        float baseScale = Math.max(140f, localMaxRadius * 0.60f);
        for (int i = 0; i < emojiParticles.size(); i++) {
            EmojiParticle p = emojiParticles.get(i);
            float localT = (progress - p.delay) / Math.max(0.2f, 1f - p.delay);
            if (localT <= 0f || localT >= 1f) continue;

            float easeOut = 1f - (float) Math.pow(1f - localT, 2.4);
            float px;
            float py;
            float rotDeg;

            if (emojiTrail == EMOJI_TRAIL_VORTEX) {
                // Вихрь: закручивается вокруг центра по спирали и расширяется
                float swirlAngle = p.angleRad + easeOut * 3.4f;
                float dist = (startRadius * 0.25f) + (localMaxRadius * 0.90f * p.speedMult * easeOut);
                px = centerX + (float) Math.cos(swirlAngle) * dist;
                py = centerY + (float) Math.sin(swirlAngle) * dist;
                rotDeg = p.startSpin + easeOut * 220f;
            } else if (emojiTrail == EMOJI_TRAIL_RISE) {
                // Подъём: эмодзи всплывают вверх с волнообразным покачиванием
                float riseDist = localMaxRadius * 1.15f * p.speedMult * easeOut;
                float sway = (float) Math.sin(localT * p.wobbleFreq) * (localMaxRadius * 0.16f) * p.xOffsetRatio;
                px = centerX + (p.xOffsetRatio * localMaxRadius * 0.45f * easeOut) + sway;
                py = centerY - riseDist + (localMaxRadius * 0.15f * (1f - easeOut));
                rotDeg = p.startSpin + (float) Math.sin(localT * 6f) * 18f;
            } else {
                // Веер (по умолчанию): бодрый радиальный разлёт
                float dist = (startRadius * 0.35f) + (localMaxRadius * 0.92f * p.speedMult * easeOut);
                float wobble = (float) Math.sin(localT * p.wobbleFreq) * p.wobbleAmp * easeOut;
                float cosA = (float) Math.cos(p.angleRad);
                float sinA = (float) Math.sin(p.angleRad);
                px = centerX + cosA * dist - sinA * wobble;
                py = centerY + sinA * dist + cosA * wobble;
                rotDeg = p.startSpin + p.spinSpeed * easeOut;
            }

            float popScale = (localT < 0.22f)
                ? (localT / 0.22f) * 1.15f
                : (1.15f - ((localT - 0.22f) / 0.78f) * 0.30f);

            float alpha = 1f;
            if (localT < 0.10f) {
                alpha = localT / 0.10f;
            } else if (localT > 0.58f) {
                alpha = 1f - ((localT - 0.58f) / 0.42f);
            }
            int alphaByte = Math.min(255, Math.max(0, Math.round(alpha * 255f)));
            if (alphaByte <= 2) continue;

            float glyphSize = baseScale * p.sizeMult * popScale;
            float haloR = glyphSize * 0.72f;

            int haloCenterColor = Color.argb(Math.round(alphaByte * 0.34f), 220, 240, 255);
            int haloEdgeColor = Color.argb(0, 220, 240, 255);
            emojiHaloPaint.setShader(new RadialGradient(px, py, Math.max(1f, haloR), haloCenterColor, haloEdgeColor, Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, haloR, emojiHaloPaint);

            canvas.save();
            canvas.translate(px, py);
            canvas.rotate(rotDeg);
            emojiParticlePaint.setAlpha(alphaByte);
            emojiParticlePaint.setTextSize(glyphSize);
            Paint.FontMetrics fm = emojiParticlePaint.getFontMetrics();
            float textY = -(fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(p.glyph, 0f, textY, emojiParticlePaint);
            canvas.restore();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isPreviewMode) {
            return false;
        }
        if (animActive) return false;

        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float dx = event.getX() - centerX;
            float dy = event.getY() - centerY;
            if (dx * dx + dy * dy <= touchRadius * touchRadius) {
                triggerDrop(null);
                return true;
            }
        }
        return false;
    }
}