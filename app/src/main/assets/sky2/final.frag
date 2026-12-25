// What reaches the screen: the picture with a soft glow round its bright parts, through the filmic curve, darkened
// behind the text the way a photographer's graduated filter darkens a sky (so white letters read, and clouds keep
// their shape), with frosted glass under the day's times, and a fine grain so slow gradients never show steps.
uniform sampler2D tScene;
// (0.18.2) xy: the part of tScene that holds the picture (1, 1; less while the Sun is dragged on a phone that cannot
// keep up: RealSkyEngine.busyScale); zw: half a texel of tScene, to keep its edge from bleeding in.
uniform vec4 uSceneScale;
uniform sampler2D tBlur;
uniform vec4 uText;       // x: bottom of the text written on the sky (px from the top); y: the middle of words written
                          // lower on it (the ringing screen's Adhan, px), z: their half height (px); 0 = none
uniform vec4 uPanel;      // top of the glass (px from the top; beyond the view = none), corner radius (px), tint 0..1,
                          // how much of it is there (0..1): + light glass, - dark glass
uniform vec3 uPanelTint;  // the glass's own colour (display)
uniform float uSceneBlur; // (10 Dec 2026) the scene out of focus behind the weather's scrolled cards, 0..1
uniform float uFade;      // 0 = not yet shown (the waiting sky and the page's colour) .. 1 = fully shown
uniform float uCover;     // how much of the sky is cloud, 0..1
uniform vec4 uSunPart;    // w: how much of the day's light an overcast takes, 0..1 (scene.frag)
out vec4 o;

// Relative luminance at most `lim`, bright parts eased down rather than cut (their shapes stay).
vec3 easeTo(vec3 c, float lim) {
    float l = luma(c);
    if (l <= lim * 0.5) return c;
    float x = (l - lim * 0.5) / (lim * 0.5);
    float y = lim * 0.5 + lim * 0.5 * (1.0 - exp(-x));
    return c * (y / l);
}

// The exposure of the day (0.13). With the Sun high everything is bright, and the filmic curve's shoulder pressed the
// sunlit clouds, their shaded sides and the blue of the sky into one pale range: 0.12's clouds were flat at midday,
// though their pictures hold a light and shade of ten to one. So the day is exposed for its brightest things, as a
// photographer exposes a sky: the blue deepens and the clouds keep their modelling. The hours of colour and the
// night keep the exposure they had.
// (0.14) And the hour of colour is exposed for the bright sky round the Sun, as every photograph of a sunset is:
// held up for the land, the horizon was one flat band of the brightest orange the screen has, with a hard upper edge
// where the sky came back into range. A little darker, the glow runs out of the Sun's place by degrees, the upper sky
// is a deeper blue for the clouds to burn against, and the land stands darker against it.
float exposure() {
    return mix(1.0, 0.70, smoothstep(6.0, 28.0, uSunEl)) * mix(1.0, 0.74, hourOfColour());
}

// (16 December 2026) The ringing screen's Adhan words, in the middle of the sky, where at Asr the Sun and the brightest
// cloud stand behind them: how much of the same filter they ask for at a point (0..1). Light (0.85): the words carry their
// own two-layer shade (RingAdhanWords); at 0.60 and 0.68 it showed on a white veil as a grey band. Wider than the words (the whole
// width) and falling away over more than their own height again above and below, so that it reads as the light of the
// sky and never as an oval.
float wordsShade(vec2 vp) {
    if (uText.y <= 0.0) return 0.0;
    vec2 q = (vp - vec2(0.5 * uView.x, uText.y)) / vec2(1.10 * uView.x, max(uText.z, 0.04 * uView.y) + 0.10 * uView.y);
    return smoothstep(1.70, 0.25, length(q));
}

// How bright the sky may be at a height of the view where text is written on it. The letters carry a soft dark
// shadow of their own (TodayScreen, SkyText), so the sky behind them need not be as dark as bare white text would
// ask: at most 0.26 behind the small text (3.4:1 before the shadow), 0.40 behind the large countdown. Below the
// text the limit lifts gradually, so it reads as the natural darkening of the upper sky and not as a band.
// (0.12: the darkening is a soft shade behind the text itself, an oval that fades out on every side. Darkening the
// whole upper sky turned every bright cloud in it grey, on the very part of the screen where the clouds are: the
// owner found the clouds bland.)
float textLimit(vec2 vp) {
    float lim = 1.0, cap = uText.x;
    if (cap > 0.0) {
        vec2 q = (vp - vec2(0.5 * uView.x, cap - 0.085 * uView.y)) / vec2(0.44 * uView.x, 0.125 * uView.y);
        lim = mix(1.0, 0.58, smoothstep(1.70, 0.25, length(q)));
    }
    return min(lim, mix(1.0, 0.85, wordsShade(vp)));
}

void main() {
    vec2 uv = gl_FragCoord.xy / uRes;
    vec2 vp = vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y) * (uView / uRes);
    vec3 c = texture(tScene, min(uv * uSceneScale.xy, uSceneScale.xy - uSceneScale.zw)).rgb;
    vec3 b = texture(tBlur, uv).rgb;
    // (10 December 2026, measured on the owner's Samsung recording) As the weather's cards are scrolled up, the scene
    // behind them goes out of focus with the finger, not darker: sharp at rest, a soft wash of its own colours once the
    // page has moved some 160 dp. First towards the soft copy, then towards a wider one, so the blur seems to grow.
    if (uSceneBlur > 0.0) {
        vec2 o = vec2(34.0) / uView;
        vec3 w = vec3(0.0);
        for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) w += texture(tBlur, uv + vec2(float(i), float(j)) * o).rgb;
        w /= 25.0;
        // (Its fine detail goes as Samsung's was measured to go, frame by frame, with the page's travel s (0..1 of
        // 158 dp): some 12% gone at a fifth of the way, 31% at two fifths, 55% at three, 75% at four, all at the end.
        // Mixing towards the soft copy takes detail away faster than the mix itself, hence the curve.)
        float m = pow(uSceneBlur, 1.4) * (0.66 + 0.34 * smoothstep(0.8, 1.0, uSceneBlur));
        vec3 soft = mix(b, w, m);
        c = mix(c, soft, m);
        b = soft;
    }
    // Glow: only what is brighter than white spreads far; a breath of softness everywhere.
    c += max(b - 1.1, 0.0) * 0.10 + (b - c) * 0.02;

    // Frosted glass: the scene behind it out of focus, tinted with the page.
    float inPanel = 0.0;
    if (vp.y > uPanel.x - 1.0) {
        float r = uPanel.y;
        vec2 q = vec2(min(vp.x, uView.x - vp.x), vp.y - uPanel.x);
        float d = (q.x < r && q.y < r) ? r - length(vec2(r) - q) : min(q.y, 1e4);
        // (16 December 2026) How much of it is there (uPanel.w's size) is taken in below, with its colour.
        inPanel = saturate(d + 0.5);
    }

    float ex = exposure();
    vec3 d = toneLinear(c * ex);
    // The hour of colour is printed as a photographer prints it: a little richer than the rest of the day.
    d = clamp(mix(vec3(luma(d)), d, 1.07 + 0.24 * smoothstep(14.0, 3.0, uSunEl) * (1.0 - uNight)), 0.0, 1.0);
    // (25 December 2026) By day the glare close round the Sun is as white as the Sun, and its path ended in nothing: where
    // the sky there is nearly white it is turned to the pale gold of glare, so that the white disc is seen in it.
    if (uSunEl > 4.0) {
        vec3 sp0 = viewPoint(uSunDir);
        float sd = length(vp - sp0.xy) / (0.00945 * uCam.x);
        float crown = smoothstep(0.95, 1.20, sd) * exp(-pow(max(sd - 1.2, 0.0) / 2.4, 1.5)) * step(0.0, sp0.z) * smoothstep(5.0, 11.0, uSunEl) * mix(1.0, 0.35, uSunPart.w);
        d = mix(d, vec3(1.0, 0.84, 0.52), 0.85 * crown * smoothstep(0.45, 0.80, luma(d)));
    }
    // The graduated filter: one smooth darkening towards the text, as strong as the brightest thing likely to stand
    // behind it needs (a sunlit cloud when there are clouds, the sky itself when it is clear). Shapes and colours
    // keep their relations; only then is anything still too bright eased down.
    float lim = textLimit(vp);
    // The Sun itself is never dimmed: at midday it stands just under the text, and a dimmed Sun is a smudge. Its
    // disc, its rays and the glare round it keep all their light (what the filter would have made of them is simply
    // not used there); the letters' own shadow carries them. Nor is the Moon, the brightest thing of the night.
    float keep = 0.0;
    if (lim < 1.0 && uSunEl > -2.0) {
        vec3 sp = viewPoint(uSunDir);
        // (Behind the ringing screen's words, where it stands at Asr, its disc and the glare close round it only: kept
        // whole there, its glare was a white patch under the words.)
        vec2 ds = (vp - sp.xy) / (mix(0.13, 0.05, wordsShade(sp.xy)) * uView.x);
        keep = exp(-dot(ds, ds)) * step(0.0, sp.z) * smoothstep(-2.0, 1.0, uSunEl);
    }
    if (lim < 1.0 && uMoonLit.w > 0.0 && uNight > 0.05) {
        vec3 mp = viewPoint(normalize(uMoon.xyz));
        vec2 dm = (vp - mp.xy) / (0.06 * uView.x);
        keep = max(keep, exp(-dot(dm, dm)) * step(0.0, mp.z) * uMoonLit.w);
    }
    vec3 open = d;
    if (lim < 1.0) {
        float clouds = saturate(uCover * 2.0);
        float sunlit = luma(toneLinear((mSunCloud() + mAmbTop()) * ex));
        float clear = luma(toneLinear((mAmbTop() * 1.25 + mAmbLow() * 0.25) * ex));
        float ref = max(mix(clear, max(sunlit, clear), smoothstep(0.0, 0.3, clouds)), 1e-3);
        // (Only part of the way by the filter: a sky dimmed all the way to what its brightest cloud asks is a dull
        // sky. The rest is taken from the brightest parts alone.)
        float k = mix(1.0, min(1.0, lim / ref * 1.25), 0.6);
        d *= k;
        // Dimmed warm light turns muddy; as the eye sees shade, it is cool. Lean the darkened part towards blue.
        d = mix(d, luma(d) * vec3(0.88, 0.97, 1.16), 0.5 * (1.0 - k));
        // (0.37) Eased in as the limit comes on: easeTo bends everything over half the limit, so taken whole right
        // from the oval's edge, where the limit is still 1, a bright sky stepped down by a tenth along one sharp
        // curve across the upper screen (the ring's midday sky, under its overcast).
        d = mix(d, easeTo(d, lim), saturate((1.0 - lim) / 0.12));
        d = mix(d, open, keep);
    }

    if (inPanel > 0.0) {
        vec3 g = toneLinear(b * ex);
        vec3 tint = pow(uPanelTint, vec3(2.2));
        float shown = min(abs(uPanel.w), 1.0);
        if (uPanel.w > 0.0) {
            // Light glass: dark ink must read on it, so it never falls below a bright haze. The scene behind it is
            // lifted whole (its light and shade keep their relations), not only its dark parts.
            const float floorL = 0.60;
            float l0 = luma(g);
            float l1 = floorL + 0.02 + (0.98 - floorL) * saturate((l0 - 0.06) / 0.62);
            // Its colours keep their hue, much paler: frosted, not painted.
            g = mix(g * (l1 / max(l0, 1e-3)), vec3(l1), 0.62);
            g = min(g, vec3(1.0));
            g = mix(g, tint, uPanel.z * 0.3);
            float l = luma(g);
            if (l < floorL) g = mix(g, vec3(1.0), (floorL - l) / max(1.0 - l, 1e-3));
        }
        // (16 December 2026) A light glass going away as the weather opens (the light theme's) clears to the scene
        // behind it within the first half of the way, then is gone: made see-through evenly all the way, as it was,
        // its pale frost lay over the night's dark sky and the weather's dark cards for two frames, a light grey wash.
        // (Not by way of the dark page's colour: by day the weather's cards stand on the bright sand, and the glass
        // went dark between the two, a dark flash on the bench.)
        if (uPanel.w > 0.0) {
            g = mix(g, d, smoothstep(1.0, 0.5, shown));
            inPanel *= min(shown * 2.0, 1.0);
        } else {
            // Dark glass, clear: the land is seen through it as through sunglasses, its forms and its texture kept,
            // a little out of focus; white letters read on it because nothing behind it is left brighter than they
            // can stand against. It is as dark as the brightest part of the scene behind it asks, all over, so light
            // and shade keep their relations.
            g = mix(d, g, 0.45);
            float top = 1.0 - uPanel.x / uView.y;
            float ref = 0.0;
            for (int i = 0; i < 6; i++) {
                vec2 at = vec2(0.18 + 0.32 * float(i % 3), top * (i < 3 ? 0.30 : 0.78));
                ref = max(ref, luma(toneLinear(texture(tBlur, at).rgb * ex)));
            }
            g *= min(0.82, 0.20 / max(ref, 1e-3));
            // (Dimmed warm light alone turns to mud: the glass cools what it dims, a little.)
            g = mix(g, luma(g) * vec3(0.86, 0.97, 1.15), 0.22);
            g = mix(g, tint, uPanel.z * 0.25);
            g = easeTo(g, 0.24);
            inPanel *= shown;
        }
        // A hairline of light along the upper edge of the glass (going with a light glass as it darkens).
        float edge = smoothstep(2.5, 0.0, abs(vp.y - uPanel.x - 1.0)) * 0.10 * (uPanel.w > 0.0 ? smoothstep(0.5, 1.0, shown) : 1.0);
        d = mix(d, g + edge, inPanel);
    }

    vec3 s = srgb(d);
    s += (ign(gl_FragCoord.xy + float(uFrame % 64) * 5.588) - 0.5) / 255.0 * 1.2;
    // The scene comes in out of what stood there while it was being made ready: a dusky sky (RealSky.WAITING_SKY)
    // above, the page's own colour where the glass will be.
    o = vec4(mix(mix(vec3(0.149, 0.208, 0.361), uPanelTint, inPanel), s, uFade), 1.0);
}
