/**
 * Renders a palette entry (r, theta) as a display colour at EQUAL perceived
 * lightness, with r mapped to saturation (chroma) — not to brightness.
 *
 * Model: OKLCH (perceptually uniform).
 *   L  = fixed for every colour (FIXED_L)            → equal luminosity
 *   C  = r · C_MAX                                     → r = saturation
 *   h  = ryb θ mapped to OKLCH hue (piecewise-linear)  → wheel position
 *
 * C_MAX = 0.1275 is the largest OKLCH chroma that stays inside sRGB at EVERY
 * hue when L = 0.75 (limiting hue ≈ 200°, cyan). Using one constant keeps r
 * proportional across hues, so r = 0.9 is "equally saturated" for yellow and blue.
 * Change FIXED_L only together with C_MAX:
 *   L 0.60 → 0.102 | 0.65 → 0.1105 | 0.70 → 0.119 | 0.75 → 0.1275 | 0.80 → 0.100
 */
const FIXED_L = 0.75;
const C_MAX = 0.1275;

/**
 * Anchors: RYB wheel θ (blue = 0, yellow = +120, red = −120) → OKLCH hue (deg).
 * OKLCH hue runs the opposite way to θ, so the table is walked by θ ascending.
 */
const ANCHORS: ReadonlyArray<[theta: number, oklchHue: number]> = [
    [-180, 415], // orange   (= 55° + 360)
    [-120, 385], // red      (= 25° + 360)
    [ -60, 310], // violet
    [   0, 264], // blue
    [  60, 150], // green
    [ 120, 100], // yellow
    [ 180,  55], // orange
];

/** Maps RYB θ ∈ [−180, 180] to OKLCH hue ∈ [0, 360). */
export function rybThetaToOklchHue(theta: number): number {
    const t = ((((theta + 180) % 360) + 360) % 360) - 180;
    for (let i = 0; i < ANCHORS.length - 1; i++) {
        const [t0, h0] = ANCHORS[i];
        const [t1, h1] = ANCHORS[i + 1];
        if (t >= t0 && t <= t1) {
            const h = h0 + ((t - t0) / (t1 - t0)) * (h1 - h0);
            return ((h % 360) + 360) % 360;
        }
    }
    return 264;
}

/** OKLCH → sRGB hex. Inputs are guaranteed in gamut by C_MAX. */
export function oklchToHex(L: number, C: number, hDeg: number): string {
    const h = (hDeg * Math.PI) / 180;
    const a = C * Math.cos(h);
    const b = C * Math.sin(h);
    const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3;
    const m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3;
    const s = (L - 0.0894841775 * a - 1.291485548 * b) ** 3;
    const lin = [
        4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
        -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
        -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
    ];
    return (
        '#' +
        lin
            .map((v) => {
                const c = Math.min(1, Math.max(0, v));
                const g = c <= 0.0031308 ? 12.92 * c : 1.055 * c ** (1 / 2.4) - 0.055;
                return Math.round(g * 255).toString(16).padStart(2, '0');
            })
            .join('')
    );
}

/** Display colour for a palette entry: equal lightness, r = saturation. */
export function paletteColor(r: number, theta: number): string {
    return oklchToHex(FIXED_L, Math.min(1, Math.max(0, r)) * C_MAX, rybThetaToOklchHue(theta));
}

/** True if OKLCH (L, C, h) is displayable in sRGB. */
function inGamut(L: number, C: number, hDeg: number): boolean {
    const h = (hDeg * Math.PI) / 180;
    const a = C * Math.cos(h);
    const b = C * Math.sin(h);
    const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3;
    const m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3;
    const s = (L - 0.0894841775 * a - 1.291485548 * b) ** 3;
    return [
        4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
        -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
        -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
    ].every((v) => v >= -1e-6 && v <= 1 + 1e-6);
}

/** Largest in-gamut OKLCH chroma at (L, h), by bisection. */
export function maxChroma(L: number, hDeg: number): number {
    let lo = 0;
    let hi = 0.4;
    for (let i = 0; i < 30; i++) {
        const mid = (lo + hi) / 2;
        if (inGamut(L, mid, hDeg)) lo = mid;
        else hi = mid;
    }
    return lo;
}

/**
 * TRUE-APPEARANCE fill for a palette entry.
 * Position on the wheel stays (r, theta); the dot is filled with the paint's own lightness.
 *
 * @param r     saturation, 0 (grey) … 1 (most saturated displayable at this L and hue)
 * @param theta RYB wheel angle in degrees (blue 0, yellow +120, red −120)
 * @param L     the paint's natural OKLCH lightness, 0 (black) … 1 (white)
 */
export function paletteAppearance(r: number, theta: number, L: number): string {
    const h = rybThetaToOklchHue(theta);
    const rc = Math.min(1, Math.max(0, r));
    return oklchToHex(L, rc * maxChroma(L, h), h);
}
