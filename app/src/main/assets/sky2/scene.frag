// Puts the picture together, in linear light: the sky of the moment, the Sun and the Moon, the stars, the layers of
// cloud in the light of the moment, and under them the land (a path-traced picture relit) and the water (drawn live).

uniform sampler2D tSky;       // the clear sky for every direction in view (sky.frag)
uniform sampler2D tNoise2D;
uniform sampler2D tCloud0;    // the three layers of cloud, lit (layer.frag): high, middle, low
uniform sampler2D tCloud1;
uniform sampler2D tCloud2;
uniform vec4 uCloudF0, uCloudF1, uCloudF2;   // each layer's picture: px across the phone's view, row of the horizon, width, height
uniform vec4 uSunPart;        // how far the low clouds stand apart round the Sun (0..1); how strong a halo the ice above draws;
                              // how much of the Sun's light the sky as a whole takes from the land (an overcast, a cloud
                              // over the Sun); how overcast the sky is
uniform vec4 uCloudD;         // how far the wind has slid each layer (px of its picture); 1 = there are clouds at all
uniform sampler2D tLandA;     // the land: its colour under white light, and where it is (alpha)
uniform sampler2D tLandK;     // the land lit by a plain white sky
uniform sampler2D tLandG;     // how far it is (16 bits, log)
uniform sampler2D tLandM;     // R: under water, G: moves in the wind, B: takes snow in winter
uniform sampler2D tLandLit;   // its shading under the Sun and the glow of the moment (lit.frag)
uniform vec4 uLandInfo;       // 1 if there is a land picture, the water's level (m under the eye; 0 = none), the
                              // brightest shading stored, 1 if there is a mask
uniform vec3 uCelX, uCelY, uCelZ, uGalN, uGalC;   // the turning sky: celestial axes, the Milky Way's pole and centre
uniform vec4 uSky;            // aurora strength, meteor (0..1 along its track, 0 = none), lightning flash, rainbow
uniform vec4 uFlash;          // lightning: where it flashes (a direction), and how bright it is this instant (0 = none)
uniform vec4 uBolt;           // a stroke to the ground (0.14): its bearing (degrees right of the scene's middle), how high
                              // its top stands (degrees), how bright it is this instant (0 = none), a number of its own
uniform vec4 uLand;           // biome, season (0 winter .. 1 summer), snow, wetness
uniform sampler2D tLandA2;    // the land's colours in the season the year is turning to (0.14; the same pictures
uniform sampler2D tLandK2;    // again where a scenery has no other season), and
uniform vec4 uSeason;         // how far it has turned, 0..1; how much of its own snow the renderer lays (0: the pictures carry it)
uniform vec4 uAir;            // mist near the ground, rain here, wind strength, dust
uniform vec4 uFog;            // fog lying on the ground or the water (0.14): how much, 0..1; the wind without a touch's breath (0.33); -, -
uniform vec4 uWater;          // roughness of the water (0 glass .. 1 storm), its clearness, how far its waves have run (WaveClock), -
uniform vec4 uTouch;          // where the scene was last touched (px), seconds since, strength
uniform vec4 uBirds;          // a flock crossing the sky: how far across (0..1; below 0 = none), its height (of the
                              // view's width above the horizon), its seed, +1 left to right / -1 right to left
uniform vec4 uMeteor;         // a shooting star: how far along its track (0..1; 0 = none), where it starts (x, y, of the
                              // view's width from the top-left), its bearing (radians from straight down)

out vec4 o;

// (0.35) The noise tile (tNoise2D) has mipmaps, and nearly all of its reads stand in branches taken by some pixels and
// not by their neighbours (the water, the beach, a cloud in a flash, the fog, the night), where a GPU's own measure of
// how fast a coordinate changes from pixel to pixel is undefined: what one GPU drew there another did not. Each read is
// told that change instead (textureGrad), worked out from the geometry; where the measure is defined it is the same.
// A point q on a level plane seen along a ray (x across, y ahead; h: how far the plane lies under, or over, the eye, in
// q's units): how it moves from one pixel of this pass to the next. xy: a pixel across; zw: a pixel down.
vec4 planeD(vec2 q, float h) {
    vec2 r = uView / uRes;
    float a = abs(q.y);
    return vec4(a / uCam.x * r.x, 0.0, q * (a / (uCam.x * max(abs(h), 1e-4))) * r.y);
}
// How a direction's elevation (degrees) changes from one pixel of this pass to the next: across, down.
vec2 elD(vec3 rd) {
    vec2 r = uView / uRes;
    float c = max(sqrt(max(1.0 - rd.y * rd.y, 0.0)), 1e-4);
    float k = max(rd.z, 1e-4) / (uCam.x * DEG);
    return vec2(abs(rd.y * rd.x) / c * k * r.x, c * k * r.y);
}

vec3 skyAt(vec2 vp) { return texture(tSky, vec2(vp.x / uView.x, 1.0 - vp.y / uView.y)).rgb; }


// ---- The night ----------------------------------------------------------------------------------------------------

// Faint stars fixed to the turning sky, so they rise and set with the night.
vec3 faintStars(vec3 d, float alt) {
    vec3 c = vec3(dot(d, uCelX), dot(d, uCelY), dot(d, uCelZ));
    vec3 a = abs(c);
    vec2 uv; float face;
    if (a.x > a.y && a.x > a.z) { uv = c.yz / a.x; face = c.x > 0.0 ? 0.0 : 1.0; }
    else if (a.y > a.z) { uv = c.xz / a.y; face = c.y > 0.0 ? 2.0 : 3.0; }
    else { uv = c.xy / a.z; face = c.z > 0.0 ? 4.0 : 5.0; }
    vec3 sum = vec3(0.0);
    for (int k = 0; k < 2; k++) {
        float n = k == 0 ? 190.0 : 420.0;
        vec2 g = uv * n;
        vec2 id = floor(g);
        vec2 r = hash22(id + face * 37.0 + float(k) * 91.0);
        float m = hash12(id * 1.37 + face * 11.0 + float(k) * 7.0);
        float keep = step(k == 0 ? 0.90 : 0.86, m);
        vec2 dlt = fract(g) - (0.2 + 0.6 * r);
        float px = n * 2.0 / uCam.x * 0.55;
        float spot = exp(-dot(dlt, dlt) / (px * px * (k == 0 ? 1.6 : 0.9)));
        float mag = pow(hash12(id + 5.0 + face), 6.0);
        float tw = 0.75 + 0.25 * sin(uTime * (2.0 + 5.0 * r.x) + r.y * 40.0) * smoothstep(40.0, 5.0, alt);
        vec3 tint = mix(vec3(1.0, 0.86, 0.72), vec3(0.78, 0.86, 1.0), r.y);
        sum += keep * spot * tw * tint * (k == 0 ? 0.035 + 0.75 * mag : 0.012 + 0.20 * mag);
    }
    return sum;
}

// The Milky Way as it is: NASA's map of the whole sky without its stars (Deep Star Maps 2020, public domain), fixed
// to the turning sky, so the bright centre, the dust lanes and the Magellanic Clouds stand where they really do for
// the place and the hour. (The picture runs right ascension leftwards from 0 h in its middle.)
uniform sampler2D tMilky;
uniform sampler2D tMilkyHi;     // the sky round the galactic centre, sharp, with its stars (nightsky.py `hi`)
// Where that cut lies in the whole map (u0, v0, du, dv), and how its brightness compares with the whole map's.
const vec4 MILKY_HI = vec4(0.635, 0.411, 0.250, 0.500);
const float MILKY_HI_GAIN = 1.667;       // (the cut holds 0.6 of the glow in the whole map's units, and the stars over it)

// The Milky Way and, where the sharp cut covers it, the stars themselves; a = how much of this is the sharp cut.
vec4 milkyWay(vec3 d) {
    vec3 c = vec3(dot(d, uCelX), dot(d, uCelY), dot(d, uCelZ));
    vec2 uv = vec2(fract(0.5 - atan(c.y, c.x) / (2.0 * PI)), 0.5 - asin(clamp(c.z, -1.0, 1.0)) / PI);
    vec3 t = pow(texture(tMilky, uv).rgb, vec3(2.2));
    // (As a long exposure shows it: its bright parts brought out, its colour kept.)
    t = t * (0.55 + 1.6 * luma(t)) * 0.20;
    vec2 h = (uv - MILKY_HI.xy) / MILKY_HI.zw;
    float sharp = smoothstep(0.0, 0.07, h.x) * smoothstep(1.0, 0.93, h.x) * smoothstep(0.0, 0.07, h.y) * smoothstep(1.0, 0.93, h.y);
    if (sharp > 0.0) {
        vec3 s = pow(texture(tMilkyHi, h).rgb, vec3(2.2)) * MILKY_HI_GAIN;
        t = mix(t, s * (0.55 + 1.6 * min(luma(s), 1.0)) * 0.20, sharp);
    }
    return vec4(t, sharp);
}

// The aurora: curtains of light a hundred kilometres up and more, folded along the far sky, green at their sharp
// lower border and fading upward into red and violet, with fine rays along the field lines. They drift and pulse.
// (djit: how jit differs at the next pixel across and down: it moves each layer's height, and so how fast the pattern
// changes from pixel to pixel; until 0.34 the GPU measured that itself, and the curtains owe their softness to it.)
vec3 aurora(vec3 rd, float jit, vec2 djit) {
    float s = uSky.x;
    if (s <= 0.01 || rd.y < 0.03) return vec3(0.0);
    vec3 col = vec3(0.0);
    for (int i = 0; i < 20; i++) {
        float h = 95.0 + (float(i) + jit) * 8.0;
        vec2 p = rd.xz * (h / rd.y);
        vec2 q = p * 0.0035 + vec2(uTime * 0.0035, uTime * 0.0011);
        vec4 dq = (planeD(p, h) + vec4(p * (8.0 * djit.x), p * (8.0 * djit.y)) / h) * 0.0035;
        vec2 wx = dq.xy * 0.33, wy = dq.zw * 0.33;
        float w = textureGrad(tNoise2D, q * 0.33 + 0.3, wx, wy).r;
        // (The next two are read where w bends them: how w itself changes to the next pixel, as the GPU would find it.)
        float dwx = textureGrad(tNoise2D, (q + dq.xy) * 0.33 + 0.3, wx, wy).r - w, dwy = textureGrad(tNoise2D, (q + dq.zw) * 0.33 + 0.3, wx, wy).r - w;
        float band = 1.0 - abs(textureGrad(tNoise2D, vec2(q.x * 0.55 + w * 0.6, q.y * 0.13 + 0.2),
            vec2(dq.x * 0.55 + dwx * 0.6, dq.y * 0.13), vec2(dq.z * 0.55 + dwy * 0.6, dq.w * 0.13)).g * 2.0 - 1.0);
        float fil = pow(band, 10.0);
        float ray = 0.45 + 0.55 * textureGrad(tNoise2D, vec2(q.x * 11.0 + w * 4.0, q.y * 1.1 + uTime * 0.01),
            vec2(dq.x * 11.0 + dwx * 4.0, dq.y * 1.1), vec2(dq.z * 11.0 + dwy * 4.0, dq.w * 1.1)).r;
        float hk = (h - 95.0) / 160.0;
        float profile = smoothstep(0.0, 0.05, hk) * exp(-hk * 3.4);
        vec3 c = mix(vec3(0.16, 1.0, 0.42), vec3(0.55, 0.18, 0.80), smoothstep(0.22, 0.85, hk));
        float where = smoothstep(180.0, 650.0, length(p)) * smoothstep(0.30, 0.62, w) * smoothstep(0.045, 0.16, rd.y);
        col += c * fil * ray * profile * where;
    }
    return col * s * 0.30 * (0.75 + 0.25 * sin(uTime * 0.23));
}

// The Moon as a lit sphere with its real face (NASA's map from the Lunar Reconnaissance Orbiter, public domain): its
// phase, the seas and the bright rayed craters where they are, earthshine on the dark part.
// (0.27) Its face turned as it is seen from the place at the moment: uMoonF0..2 take a point of the disc (x right, y down,
// z towards the camera) to the Moon's own axes (x longitude 0, y 90° E, z its north pole: the axis's tilt on the sky and
// the libration, MoonLook.faceOf); uMoonF0.w is its true size against the mean (perigee, apogee).
uniform sampler2D tMoon;
uniform vec4 uMoonF0;
uniform vec3 uMoonF1;
uniform vec3 uMoonF2;
vec4 moonDisc(vec3 rd) {
    float vis = uMoonLit.w;
    if (vis <= 0.0) return vec4(0.0);
    vec3 m = normalize(uMoon.xyz);
    float rad = 0.0135 * uMoonF0.w;              // drawn larger than life, as the eye remembers it (and as the Sun is)
    vec3 right = normalize(cross(vec3(0.0, 1.0, 0.0), m));
    vec3 up = cross(m, right);
    vec2 q = vec2(dot(rd, right), dot(rd, up)) / rad;
    if (uCam.w > 0.5) q.x = -q.x;
    float r2 = dot(q, q);
    if (r2 > 1.2) return vec4(0.0);
    float edge = smoothstep(1.0, 0.93, sqrt(r2));
    vec3 n = vec3(q.x, -q.y, sqrt(max(1.0 - r2, 0.0)));
    float lit = smoothstep(-0.04, 0.22, dot(n, normalize(uMoonLit.xyz)));
    // The point of the Moon seen there (until 0.27 its north was always up and its longitude 0 in the middle).
    vec3 sel = vec3(dot(uMoonF0.xyz, n), dot(uMoonF1, n), dot(uMoonF2, n));
    vec2 uv = vec2(0.5 + atan(sel.y, sel.x) / (2.0 * PI), 0.5 - asin(clamp(sel.z, -1.0, 1.0)) / PI);
    vec3 face = pow(texture(tMoon, uv).rgb, vec3(2.2));
    // (The full Moon is flat-lit: no darkening to its limb. Its face is given a little more contrast than the map's.)
    face = mix(face, vec3(luma(face)), 0.65);
    vec3 alb = clamp((face - 0.03) * 3.1, 0.0, 1.6);
    vec3 col = alb * vec3(1.0, 0.98, 0.93) * (lit * (1.2 + 4.2 * uNight) + 0.03 * uNight);
    return vec4(col * edge * vis, edge * vis * max(lit, 0.25 * uNight));
}

// ---- The Sun ------------------------------------------------------------------------------------------------------

// The Sun as a camera sees it: its disc (drawn a little over twice its real size, like the Moon: it is also the hand
// of this clock), white-hot when high and a clear red-gold ball when the air has dimmed it; the glare close round it;
// and the wide glow of the air it shines through. `shows`: how much of it the clouds in front let through.
#define HOT_GAIN 2.2      // (22 December 2026) a low Sun's white-hot centre against its dimmed disc's brightness
#define BLOOM_IN 0.22     // its warm bloom close round the disc (in its radii, sunLight)
#define BLOOM_OUT 0.15    // and the orange further out
vec3 sunLight(vec3 rd, float shows) {
    if (uSunEl < -3.0) return vec3(0.0);
    float th = acos(clamp(dot(rd, uSunDir), -1.0, 1.0));
    vec3 c = mSunDisc();                               // the disc's colour and brightness (white = about 40)
    // (22 December 2026: 0.7 of 0.0135 rad, SunDisc.SCALE; 0.6 from 16 December, too easy to miss low in the sky)
    // (16 December 2026, SunDisc.SCALE) The disc 0.6 of its old 0.0135 rad, so that on a low arch it can sink at an even
    // pace and keep the arch's rounded crown; its glare, glow and rays 0.8 of their old reach (thg), so that it still
    // reads as the strongest light in the sky, larger and brighter than any mark on its path.
    const float R = 0.00945;
    float sd = th / R;
    float thg = th / 0.8;
    float up = smoothstep(-3.0, -0.6, uSunEl);
    vec3 col = vec3(0.0);
    if (sd < 1.3) {
        float limb = 1.0 - 0.38 * (1.0 - sqrt(max(1.0 - sd * sd, 0.0)));
        // (The disc is there from Shuruq to Maghrib and at no other time, whatever the land in front of it is like:
        // the Sun's true height is -0.83 degrees at both.)
        // (22 December 2026) Low in the sky its centre white-hot, as a camera sees it against the bright air: the
        // dimmed red-gold disc read as a pale blob on a yellow sky.
        float hotC = smoothstep(16.0, 3.0, uSunEl) * smoothstep(0.95, 0.15, sd);
        vec3 disc = mix(c, vec3(1.0, 0.97, 0.92) * max(luma(c), 1.0) * HOT_GAIN, hotC);
        col += disc * limb * smoothstep(1.0, 0.86, sd) * shows * smoothstep(-1.10, -0.80, uSunEl);
    }
    // Round it: a tight glare, the wider glow of the air it shines through (fuller when it is low and its light
    // crosses much more air), and the fine rays a lens draws out of a point of light: by these a camera's Sun is
    // known for the Sun even against a bright sky.
    float low = smoothstep(12.0, 1.0, uSunEl);
    // (A low Sun's disc is drawn dimmer so that it keeps its colour; its glow is not.)
    vec3 cg = c * max(1.0, 9.0 / max(luma(c), 0.5));
    cg = mix(c, cg, low);
    // (0.37: the wide glow narrower and fainter as the Sun climbs. By day it spread a white haze over a third of the
    // sky, the zenith grey at midday; a clear winter noon is deep blue overhead, with a tight bright crown round the
    // Sun. A low Sun keeps all of it.)
    float wide = mix(0.40, 1.0, low), wideR = mix(0.15, 0.26, low);
    vec3 g = cg * (0.022 * exp(-thg / 0.030) * shows
                + 0.0085 * (1.0 + 3.2 * low) * mix(0.70, 1.0, low) * exp(-thg / mix(0.065, 0.085, low)) * (0.35 + 0.65 * shows)
                + 0.0018 * (1.0 + 1.2 * low) * wide * exp(-thg / wideR));
    // (22 December 2026) Low in the sky a warm bloom close round the disc, soft-edged, brighter than the air behind it:
    // it makes the Sun the brightest thing by the horizon. None by day (the noon sky keeps its blue).
    float bloomOn = smoothstep(16.0, 4.0, uSunEl) * smoothstep(-0.83, 0.6, uSunEl) * shows;
    float bo = max(sd - 0.9, 0.0);
    g += bloomOn * max(luma(c), 1.0) * (BLOOM_IN * vec3(1.0, 0.72, 0.42) * exp(-bo / 0.40)
                                       + BLOOM_OUT * vec3(1.0, 0.45, 0.15) * exp(-bo / 1.8));
    if (thg < 0.30 && shows > 0.05) {
        vec3 right = normalize(cross(vec3(0.0, 1.0, 0.0), uSunDir));
        vec3 upv = cross(uSunDir, right);
        float phi = atan(dot(rd, upv), dot(rd, right));
        float rays = pow(abs(cos(phi * 7.0)), 40.0) + 0.55 * pow(abs(cos(phi * 7.0 + 0.9)), 90.0);
        g += c * rays * 0.015 * shows * shows * exp(-thg / 0.050) * smoothstep(0.012, 0.03, thg);
    }
    return (col + g) * up;
}

// ---- The clouds ---------------------------------------------------------------------------------------------------

// A layer's window read at a direction (degrees): nothing outside it.
vec4 windowAt(sampler2D t, float az, float el) {
    vec2 uv = vec2(0.5 + az / (2.0 * SKYWIN_AZ), (SKYWIN_EL1 - el) / (SKYWIN_EL1 - SKYWIN_EL0));
    if (uv.y >= 1.0 || uv.y < 0.0 || uv.x <= 0.0 || uv.x >= 1.0) return vec4(0.0);
    // (Where one set passes out and the next comes in, the two are added: together never more than solid.)
    vec4 c = texture(t, vec2(uv.x, 1.0 - uv.y));
    return c / max(c.a, 1.0);
}

// (0.37, the ringing screen: its low horizon shows the sky up to some 53 degrees, over the windows' top at 40.) Over
// the top each layer goes on as a deck of its own kind of cloud, made here: the owner, of what came before, "the clouds
// at the top of the screen look quite weird and inconsistent". (A flat plane read from the window's low rows smeared
// every cloud into streaks like flames; the window's rows repeated upwards smeared less, but its clouds came twice and
// the high veil's fibres fanned out over the zenith.) The deck lies on a level plane at the layer's height (1), so its
// clouds come larger overhead as clouds do, alike across and up. How much of it there is and how it is lit are the
// window's own under its top, a little to either side (the light falls off away from the Sun as it does lower down),
// so it goes on from what is under it: the day's amount of cloud, the colour of the moment.
// (Taken at three places only, left, middle and right, and drawn between them as one smooth curve: taken at each
// column of the view, or every few degrees and drawn straight between, the fine detail of the window ran up the deck
// as stripes and bands.)
vec4 windowMeanAt(sampler2D t, float a, float row) {
    vec4 m = vec4(0.0);
    for (int i = -1; i <= 1; i++) for (int j = 0; j < 2; j++) m += windowAt(t, a + float(i) * 5.0, row + float(j) * 5.0);
    return m / 6.0;
}
// (The high veil is read lower down, where it is not yet under the middle one: from 22 degrees.)
vec4 windowMean(sampler2D t, float az, float row) {
    vec4 l = windowMeanAt(t, -12.0, row), c = windowMeanAt(t, 0.0, row), r = windowMeanAt(t, 12.0, row);
    float x = clamp(az / 15.0, -1.2, 1.2);
    return max(c + 0.5 * (r - l) * x + (0.5 * (r + l) - c) * x * x, vec4(0.0));
}
// Smooth noise on the plane at [q] (its change from pixel to pixel [dq]), [scale] noise tiles to a unit of height.
float deckNoise(vec2 q, vec4 dq, float scale, vec2 seed) {
    vec2 u = q * scale + seed, dx = dq.xy * scale, dy = dq.zw * scale;
    float n = 0.0, a = 0.5, sum = 0.0;
    for (int i = 0; i < 4; i++) {
        n += a * textureGrad(tNoise2D, u, dx, dy).r; sum += a;
        u = u * 2.03 + vec2(0.37, 0.71); dx *= 2.03; dy *= 2.03; a *= 0.5;
    }
    return n / sum;
}
vec4 deckAt(sampler2D t, float level, float az, float el, vec2 vp) {
    vec4 mean = windowMean(t, az, level < 0.5 ? 22.0 : 30.0);
    float cov = mean.a;
    if (cov < 0.003) return vec4(0.0);
    vec3 lit = mean.rgb / cov;
    float fpx = 1.15 * uView.x;
    vec2 q = vec2(vp.x - 0.5 * uView.x, fpx) / max(uCam.y - vp.y, 1.0);
    vec4 dq = planeD(q, 1.0);
    float a;
    vec3 c;
    if (level > 1.5) {
        // Low cloud: heaps with gaps between, their edges lit, their bodies darker; lit overhead only by the sky
        // round them, darker than lower down (never brightened), and thinning out, dark against the lit cloud above.
        float n = deckNoise(q, dq, DECK_LOW, vec2(0.0));
        float th = mix(0.66, 0.36, cov);
        a = smoothstep(th - 0.05, th + 0.09, n) * mix(1.0, DECK_THIN, smoothstep(SKYWIN_GO, 54.0, el));
        // (16 December 2026, the coordinator: a cloud cut along a straight line down the sky) As little cloud under the
        // top gives as little deck: a heap stood whole over a trace of it and ended where that trace did (under 0.003),
        // a vertical edge from the deck's foot to the top of the screen.
        a *= smoothstep(0.003, 0.06, cov);
        // (The sky under the deck is read over a little patch, not one pixel: read along one row, the sky's own fine
        // grain ran up the whole deck as faint upright lines.)
        float sky = luma(skyAt(vp)), under = 0.0;
        vec2 u0 = vec2(vp.x, uCam.y - tan(33.0 * DEG) * length(vec2(vp.x - 0.5 * uView.x, fpx)));
        for (int i = -2; i <= 2; i++) for (int j = 0; j < 2; j++) under += luma(skyAt(u0 + vec2(float(i) * 0.008, float(j) * 0.012 - 0.006) * uView.x));
        under /= 10.0;
        c = lit * mix(1.12, 0.72, smoothstep(th, th + 0.22, n)) * clamp(sqrt(sky / max(under, 1e-5)), 0.55, 1.0);
    } else {
        // High and middle cloud: a veil, thicker and thinner, lit as it is lower down: up there it still has the Sun
        // long after sunset (layer.frag).
        float n = deckNoise(q, dq, level > 0.5 ? DECK_MID : DECK_HIGH, vec2(0.53, 0.19) * level);
        // (Patchy, as such veils are, about as much as under the top: thicker and brighter where it is thick.)
        a = clamp(cov * (n - 0.2) * 3.3, 0.0, 1.0);
        // (16 December 2026) By day a sheet of cloud is crossed by a shorter path the higher it is seen: its coverage
        // was read at 22 or 30 degrees, and carried up unchanged it made the whole upper sky of the ringing screen one
        // milky white at Asr. Thinner overhead, as such a veil is in every photograph, with the blue coming through.
        // (Not in the glow of sunrise and sunset, below: there the veil overhead is the colour of the whole sky.)
        float dayD = smoothstep(4.0, 14.0, uSunEl);
        a = mix(a, 1.0 - pow(1.0 - min(a, 0.999), sin((level < 0.5 ? 22.0 : 30.0) * DEG) / max(sin(el * DEG), 0.1)), dayD);
        c = lit * (0.80 + 0.55 * n);
        // (0.37, the coordinator on the afternoon sheet: the white round the Sun covered the whole upper right.) The
        // light is read under the top, where by day a veil near the Sun is lit through and white; carried up as it was,
        // that white spread over the deck to the top of the screen. A veil is lit through only near the Sun: further
        // from it, the deck is given less light and is thinner, and the blue comes through overhead.
        float dayV = smoothstep(4.0, 14.0, uSunEl);
        if (dayV > 0.0) {
            float azs = (uCam.w > 0.5 ? -az : az) * DEG, re = (level < 0.5 ? 22.0 : 30.0) * DEG;
            vec3 here = vec3(cos(el * DEG) * sin(azs), sin(el * DEG), cos(el * DEG) * cos(azs));
            vec3 read = vec3(cos(re) * sin(azs), sin(re), cos(re) * cos(azs));
            float fall = clamp((3.0 + hg(dot(here, uSunDir), 0.6)) / (3.0 + hg(dot(read, uSunDir), 0.6)), 0.35, 1.0);
            c *= mix(1.0, fall, dayV);
            a *= mix(1.0, 0.45 + 0.55 * fall, dayV);
        }
        // Only in the glow of sunrise and sunset (the Sun from 10 degrees up to 9 down; by day a veil is white and
        // by night the Moon's): their glow kept rich, as the owner asked for "the most beautiful" pink and purple
        // clouds, the colour held a little fuller and brighter towards the top, where they are seen whole and nothing
        // is in front of them, and turned from salmon towards rose where the veil is thick and lilac where it is thin,
        // at the same brightness (the owner's "pinkish, purplish"; the lilac 15% fuller than its plain mix, so the thin
        // parts read lively rather than grey-mauve).
        float glow = smoothstep(10.0, 2.0, uSunEl) * smoothstep(-9.0, -4.0, uSunEl);
        if (glow > 0.0) {
            vec3 g = lit * (0.92 + 0.60 * n) * mix(1.0, 1.22, smoothstep(40.0, 54.0, el));
            g = max(mix(vec3(luma(g)), g, 1.18), 0.0);
            float l = luma(g);
            vec3 lilac = mix(vec3(l), vec3(0.95, 0.78, 1.15) * (l / 0.8429), 1.15);
            vec3 tint = mix(lilac, g * vec3(1.0, 0.84, 1.14), smoothstep(0.35, 0.65, n));
            c = mix(c, tint * (l / max(luma(tint), 1e-5)), glow);
        }
    }
    return vec4(c * a, a);
}

// A layer of cloud at a point of the view: colour (already multiplied by opacity) and opacity. [level]: 0 high,
// 1 middle, 2 low.
vec4 layerAt(sampler2D t, vec4 f, float slide, vec2 vp, float level) {
    // Each layer is kept as a window of the sky in equal angles (layer.frag): the point of the view, as a direction.
    float fpx = 1.15 * uView.x, dx = vp.x - 0.5 * uView.x;
    float az = atan(dx / fpx) / DEG, el = atan((uCam.y - vp.y) / sqrt(fpx * fpx + dx * dx)) / DEG;
    // (The high veil passes into its deck lower down, from 20 to 30 degrees: its picture is fibrous cirrus, and
    // stretched upwards where the window is tall its fibres hung round a high Sun like tendrils, as the owner had
    // rejected them overhead.)
    float lo = level < 0.5 ? DECK_HIGH_GO : SKYWIN_GO - 3.0, hi = level < 0.5 ? DECK_HIGH_GO + 10.0 : SKYWIN_EL1 - 1.0;
    if (el <= lo) return windowAt(t, az, el);
    vec4 deck = deckAt(t, level, az, el, vp);
    if (el >= hi) return deck;
    return mix(windowAt(t, az, el), deck, smoothstep(lo, hi, el));
}

// Round the Sun the lower clouds stand apart when the weather lets it through (uSunPart.x). Not as a round hole: in
// a wide ring round the Sun only the thin parts of the cloud go (its thick hearts stay, with sky between them), and
// only close to the Sun itself does the cloud give way altogether. (Towards the Sun a camera's glare eats the
// clouds' thin edges anyway.) Returns the layer as it is left: colour (times opacity) and opacity.
vec4 parted(vec4 c, vec2 vp, float share) {
    if (uSunPart.x <= 0.0 || c.a <= 0.0) return c;
    float th = acos(clamp(dot(viewRay(vp), uSunDir), -1.0, 1.0));
    float thin = 0.85 * share * uSunPart.x * exp(-sq(th / 0.21));
    // (16 December 2026) Where a low cloud is thick (a tower's body), it gives way only right round the Sun's disc, so
    // the Sun is still seen: given way over 4 degrees all round, as thin cloud does, the near tower of lo_congestus
    // beside the afternoon Sun went half see-through, the bright sky round the Sun through it: a smooth white glow over
    // half its body, where photographs of Gulf cumulus beside the Sun show it solid, dark, and rimmed with light. (Not
    // the middle sheets, share 0.6: there the Sun shone through a small round hole, a bright blob on the phone.)
    float clear = share > 0.8 ? mix(0.075, 0.03, smoothstep(0.6, 0.95, c.a)) : 0.075;
    float a = clamp((c.a - thin) / (1.0 - thin), 0.0, 1.0) * (1.0 - share * uSunPart.x * exp(-sq(th / clear)));
    return c * (a / c.a);
}

// All three laid over a colour, the highest first.
vec3 cloudsOver(vec3 col, vec2 vp, out float through) {
    through = 1.0;
    if (uCloudD.w < 0.5) return col;
    vec4 c = layerAt(tCloud0, uCloudF0, uCloudD.x, vp, 0.0);
    col = col * (1.0 - c.a) + c.rgb; through *= 1.0 - c.a;
    c = parted(layerAt(tCloud1, uCloudF1, uCloudD.y, vp, 1.0), vp, 0.6);
    col = col * (1.0 - c.a) + c.rgb; through *= 1.0 - c.a;
    c = parted(layerAt(tCloud2, uCloudF2, uCloudD.z, vp, 2.0), vp, 1.0);
    // Lightning in a thunderhead: for an instant the cloud is lit from within. (0.14, again: until 0.13 the flash
    // was a round white glow a quarter of the sky wide, laid over the cloud, and the cloud was gone under it. A
    // stroke inside a cloud lights the cloud: a bright heart where it is, a glow through the body round it, and the
    // cloud's own folds answer it, the bright ones more, so its forms stand out in the flash instead of vanishing;
    // veins of light run through it, different with every stroke.)
    if (uFlash.w > 0.0 && c.a > 0.0) {
        float th = acos(clamp(dot(viewRay(vp), uFlash.xyz), -1.0, 1.0));
        // (By day it is a pale glow in the cloud; in the dusk and at night it is the brightest thing in the sky.)
        float dark = mix(0.22, 1.0, smoothstep(12.0, -4.0, uSunEl));
        float form = luma(c.rgb / max(c.a, 1e-3));
        form = form / (form + 0.10);
        float fall = 0.85 * exp(-sq(th / 0.055)) + 0.40 * exp(-sq(th / 0.14)) + 0.03;
        float veins = textureGrad(tNoise2D, vp / uView.x * 3.1 + uFlash.xy * 7.0, vec2(3.1 / uRes.x, 0.0), vec2(0.0, 3.1 * uView.y / (uView.x * uRes.y))).b;
        c.rgb += c.a * vec3(0.72, 0.80, 1.0) * uFlash.w * dark * fall * (0.15 + 0.85 * form) * (0.7 + 0.6 * veins) * 0.48;
    }
    col = col * (1.0 - c.a) + c.rgb; through *= 1.0 - c.a;
    return col;
}

// A stroke of lightning from a far thunderhead's base to the ground (0.14): a thin crooked line of light with a
// glow round it, a branch leaving it part of the way down. It stands under the cloud, in front of the far sky.
vec3 bolt(vec3 rd) {
    float el = asin(clamp(rd.y, -1.0, 1.0)) / DEG;
    if (uBolt.z <= 0.0 || el < -0.2 || el > uBolt.y + 0.5) return vec3(0.0);
    float az = atan(rd.x, rd.z) / DEG;
    float s = uBolt.w;
    float down = uBolt.y - el;                                   // degrees below its top
    vec2 de = elD(rd);
    float path = uBolt.x + (textureGrad(tNoise2D, vec2(el * 0.11 + s, s * 0.37), vec2(de.x * 0.11, 0.0), vec2(de.y * 0.11, 0.0)).r - 0.5) * 2.6 * smoothstep(0.0, 2.0, down)
               + (textureGrad(tNoise2D, vec2(el * 0.53 + s * 1.7, 0.61), vec2(de.x * 0.53, 0.0), vec2(de.y * 0.53, 0.0)).g - 0.5) * 0.8
               + (textureGrad(tNoise2D, vec2(el * 2.3, s), vec2(de.x * 2.3, 0.0), vec2(de.y * 2.3, 0.0)).b - 0.5) * 0.20;
    float px = 47.0 / uRes.x;                                    // a pixel of this picture, in degrees
    float w = max(0.045, 0.85 * px);
    float d = abs(az - path);
    float line = exp(-sq(d / w)) * 9.0 + 0.16 * exp(-d / 0.30) + 0.03 * exp(-d / 1.4);
    // (The branch: it leaves the stroke a third of the way down and dies out before the ground.)
    float lean = (textureLod(tNoise2D, vec2(s * 0.71, 0.13), 0.0).r < 0.5 ? -1.0 : 1.0);
    float bd = abs(az - (path + lean * (0.35 * max(down - 0.33 * uBolt.y, 0.0) + (textureGrad(tNoise2D, vec2(el * 0.9 + s * 3.1, 0.29), vec2(de.x * 0.9, 0.0), vec2(de.y * 0.9, 0.0)).r - 0.5) * 0.5)));
    line += exp(-sq(bd / w)) * 3.5 * smoothstep(0.33 * uBolt.y, 0.40 * uBolt.y, down) * smoothstep(0.85 * uBolt.y, 0.6 * uBolt.y, down);
    return vec3(0.80, 0.86, 1.0) * uBolt.z * line * smoothstep(uBolt.y + 0.5, uBolt.y - 0.6, el);
}

// How much sky shows through the clouds in a direction.
float cloudGap(vec3 d) {
    if (uCloudD.w < 0.5) return 1.0;
    vec3 p = viewPoint(d);
    if (p.z <= 0.0) return 1.0;
    return (1.0 - layerAt(tCloud0, uCloudF0, uCloudD.x, p.xy, 0.0).a) * (1.0 - parted(layerAt(tCloud1, uCloudF1, uCloudD.y, p.xy, 1.0), p.xy, 0.6).a)
         * (1.0 - parted(layerAt(tCloud2, uCloudF2, uCloudD.z, p.xy, 2.0), p.xy, 1.0).a);
}

// ---- Life ---------------------------------------------------------------------------------------------------------

// A flock of birds far off, crossing the sky: small dark shapes with beating wings, in a loose line. How much of this
// pixel they cover.
float birds(vec2 vp) {
    if (uBirds.x < 0.0) return 0.0;
    float W = uView.x;
    vec2 c = vec2(mix(-0.12, 1.12, uBirds.w > 0.0 ? uBirds.x : 1.0 - uBirds.x) * W, uCam.y - uBirds.y * W);
    c.y += sin(uBirds.x * 9.0 + uBirds.z) * 0.012 * W;
    vec2 d = vp - c;
    if (abs(d.x) > 0.16 * W || abs(d.y) > 0.07 * W) return 0.0;
    float cover = 0.0;
    for (int i = 0; i < 9; i++) {
        float fi = float(i);
        vec2 r = hash22(vec2(fi * 7.3 + uBirds.z, uBirds.z * 3.1 + fi));
        // A ragged skein: each bird a little behind and to the side of the one before, bobbing.
        float side = mod(fi, 2.0) < 0.5 ? 1.0 : -1.0;
        float rank = floor((fi + 1.0) * 0.5);
        vec2 at = vec2(-uBirds.w * rank * 0.022 * W - uBirds.w * r.x * 0.012 * W, side * rank * 0.011 * W + (r.y - 0.5) * 0.012 * W);
        at.y += sin(uTime * 0.9 + fi * 1.7) * 0.0016 * W;
        float span = (0.0065 + 0.003 * r.x) * W;                    // half a wingspan
        float beat = sin(uTime * (5.2 + 1.6 * r.y) + fi * 2.4);
        vec2 q = d - at;
        if (dot(q, q) > span * span * 1.6) continue;
        // Two wings from the body, raised and lowered; thicker at the shoulder.
        float lift = beat * 0.55 + 0.15;
        vec2 tip = vec2(span * cos(lift), -span * sin(lift));
        vec2 qa = vec2(abs(q.x), q.y);
        float h = clamp(dot(qa, tip) / dot(tip, tip), 0.0, 1.0);
        float dist = length(qa - tip * h);
        float thick = mix(0.16, 0.05, h) * span;
        cover = max(cover, smoothstep(thick, thick * 0.35, dist));
    }
    return cover;
}

// A shooting star: a quick bright streak, brightest at its head, gone in under a second.
vec3 meteor(vec2 vp) {
    if (uMeteor.x <= 0.0) return vec3(0.0);
    float W = uView.x;
    vec2 dir = vec2(sin(uMeteor.w), cos(uMeteor.w));
    vec2 head = uMeteor.yz * W + dir * uMeteor.x * 0.30 * W;
    vec2 q = vp - head;
    float along = -dot(q, dir);                                   // behind the head: positive
    if (along < -3.0 || along > 0.16 * W) return vec3(0.0);
    float across = abs(dot(q, vec2(dir.y, -dir.x)));
    float tail = exp(-along / (0.045 * W)) * step(0.0, along) + exp(-along * along / 6.0);
    // (25 December 2026) Drawn out to a point behind its head: as wide at its end as at its head, it read as a scratch.
    float thin = mix(1.0, 0.22, smoothstep(0.0, 0.13 * W, along));
    float glow = exp(-across * across / (1.6 * thin * thin)) * thin;
    float life = smoothstep(0.0, 0.12, uMeteor.x) * (1.0 - smoothstep(0.7, 1.0, uMeteor.x));
    return vec3(0.85, 0.93, 1.0) * tail * glow * life * 1.6;
}

// ---- The sky, whole -----------------------------------------------------------------------------------------------

// Everything above the land in a direction: the air, the night's lights, the Sun, the clouds. `soft`: 0 for the view
// itself; 1 for a mirror image in water (the finest things are left out).
vec3 heavens(vec3 rd, vec2 vp, float soft, float sunShows) {
    float alt = asin(clamp(rd.y, -1.0, 1.0)) / DEG;
    vec3 col = skyAt(vp);
    if (uNight > 0.01) {
        float clear = smoothstep(0.5, 14.0, alt);
        float dark = uNight * uNight * (1.0 - 0.6 * uMoon.w * smoothstep(0.0, 0.2, uMoon.y));
        vec4 mw = milkyWay(rd);
        col += mw.rgb * smoothstep(0.55, 1.0, uNight) * clear * (1.0 - 0.7 * uMoon.w * smoothstep(0.0, 0.2, uMoon.y));
        // (Where the sharp cut has the real stars, none are made up.)
        if (soft < 0.5) col += faintStars(rd, alt) * dark * clear * (1.0 - mw.a);
        float jit = ign(gl_FragCoord.xy);
        col += aurora(rd, jit, vec2(ign(gl_FragCoord.xy + vec2(1.0, 0.0)), ign(gl_FragCoord.xy + vec2(0.0, 1.0))) - jit) * uNight * uNight;
    }
    vec4 moon = moonDisc(rd);
    col = col * (1.0 - moon.a * 0.85 * uNight) + moon.rgb;
    if (uMoonLit.w > 0.0) {
        float mm = dot(rd, normalize(uMoon.xyz));
        float mth = acos(clamp(mm, -1.0, 1.0));
        col += vec3(0.62, 0.72, 0.95) * uMoon.w * uMoonLit.w * uNight * (0.22 * exp(-mth / 0.022) + 0.050 * exp(-mth / 0.09) + 0.012 * exp(-mth / 0.30));
    }
    col += sunLight(rd, sunShows);
    // A veil of ice crystals draws a ring round the Sun, 22 degrees out: sharp and reddish on its inner edge, fading
    // outward, the sky inside it a little darker than outside.
    if (uSunPart.y > 0.0 && uSunEl > -1.0) {
        float th = acos(clamp(dot(rd, uSunDir), -1.0, 1.0)) / DEG;
        float ring = th < 21.8 ? exp(-sq((th - 21.8) / 0.45)) : exp(-(th - 21.8) / 2.6);
        col += mSunDisc() * (0.0065 * uSunPart.y * sunShows) * ring * mix(vec3(1.0, 0.72, 0.52), vec3(0.92, 0.96, 1.0), smoothstep(21.4, 23.5, th));
    }
    if (soft < 0.5) col += meteor(vp) * uNight;
    float through;
    col = cloudsOver(col, vp, through);
    // Thin cloud close to the Sun is lit through: the silver lining.
    if (uSunEl > -2.0 && through < 0.999) {
        float mu = dot(rd, uSunDir);
        col += mSunDisc() * 0.012 * min(hg(mu, 0.86), 30.0) * through * (1.0 - through) * smoothstep(-2.0, 1.0, uSunEl);
        // (25 December 2026) And its disc is seen through it, the fainter the deeper the cloud: by the medium sky's rule
        // (SunThroughCloud.at: exp(-depth / 2.4), the depth -ln(through)). Behind a middle cloud by day there was no Sun
        // at all, and its path ended in nothing. (Under an overcast a pale disc is left of it.)
        float sd = acos(clamp(mu, -1.0, 1.0)) / 0.00945;   // (sunLight's R)
        if (sd < 1.0) col += mSunDisc() * smoothstep(1.0, 0.86, sd) * smoothstep(-1.10, -0.80, uSunEl) * mix(1.0, 0.45, uSunPart.w)
            * max(pow(max(through, 1e-3), 0.4167) - through * sunShows, 0.0);
    }
    return col;
}

// ---- The land -----------------------------------------------------------------------------------------------------

// (0.14, 0.18) How much morning fog lies along a line of sight [seen] metres long, for the eye [ya] km over the fog's
// floor and a fog [HF] km deep. It lies in banks, thicker here and thinner there, and they drift ([banks]).
float fogDepth(vec3 rd, float seen, float ya, float HF, out float banks) {
    float yb = max(ya + rd.y * seen * 0.001, 0.0);
    float lay = abs(yb - ya) > 1e-4 ? HF / (yb - ya) * (exp(-ya / HF) - exp(-yb / HF)) : exp(-ya / HF);
    // (How fast the bearing and the distance change from pixel to pixel: the distance as for level ground, where the
    // sight meets the land or the water; along the sky it does not change.)
    vec2 r = uView / uRes;
    float daz = 0.8 * rd.z * rd.z / (uCam.x * max(rd.x * rd.x + rd.z * rd.z, 1e-6)) * r.x;
    float dl = seen < 1.0e5 && rd.y < 0.0 ? 0.13 * rd.z / (0.6931 * uCam.x * max(-rd.y, 1e-3)) * r.y : 0.0;
    banks = 0.65 + 0.7 * textureGrad(tNoise2D, vec2(atan(rd.x, rd.z) * 0.8 + uTime * 0.0016, 0.31 + log2(max(seen, 10.0)) * 0.13), vec2(daz, 0.0), vec2(0.0, dl)).r;
    return 3.4 * uFog.x * banks * seen * 0.001 * lay;
}

float landDist(vec2 luv) {
    vec3 g = texture(tLandG, luv).rgb;
    return exp2((g.r * 255.0 * 256.0 + g.g * 255.0) / 65535.0 * 18.0);
}

// The same, smoothly between the picture's (coarser) distance samples: where an edge is drawn from the distance
// itself (the sea's edge on a beach), steps would show.
float landDistSmooth(vec2 luv) {
    vec2 sz = vec2(textureSize(tLandG, 0));
    vec2 p = luv * sz - 0.5;
    ivec2 i = ivec2(floor(p));
    vec2 f = p - vec2(i);
    ivec2 hi = ivec2(sz) - 1;
    float v[4];
    for (int k = 0; k < 4; k++) {
        vec3 g = texelFetch(tLandG, clamp(i + ivec2(k & 1, k >> 1), ivec2(0), hi), 0).rgb;
        v[k] = (g.r * 255.0 * 256.0 + g.g * 255.0) / 65535.0 * 18.0;
    }
    return exp2(mix(mix(v[0], v[1], f.x), mix(v[2], v[3], f.x), f.y));
}

// The land at a point of its picture, in the light of the moment and seen through the air between: colour, and how
// much of the pixel it covers. `t`: how far it is (m).
vec4 landAt(vec2 luv, vec3 rd, vec3 hazeCol, out float t) {
    t = 2.0e5;
    if (uLandInfo.x < 0.5 || luv.y <= 0.0 || luv.x <= 0.0 || luv.x >= 1.0) return vec4(0.0);
    luv.y = min(luv.y, 0.9995);
    vec4 A = textureLod(tLandA, luv, 0.0);
    // (The season turning: one season's colours pass into the next's. Where a tree has dropped its leaves the sky
    // shows through it: the land's outline is each season's own.)
    if (uSeason.x > 0.001) A = mix(A, textureLod(tLandA2, luv, 0.0), uSeason.x);
    if (A.a < 0.004) return vec4(0.0);
    vec3 alb = pow(A.rgb, vec3(2.2));
    vec2 lit = texture(tLandLit, vec2(luv.x, 1.0 - luv.y)).rg;
    float S = sq(lit.r) * uLandInfo.z, G = sq(lit.g) * uLandInfo.z;
    vec3 K = pow(texture(tLandK, luv).rgb, vec3(2.2));
    if (uSeason.x > 0.001) K = mix(K, pow(texture(tLandK2, luv).rgb, vec3(2.2)), uSeason.x);
    // Winter (where the seasons are followed): snow lies on what the scenery says takes it.
    float lying = uLand.z * uSeason.y;
    if (lying > 0.01 && uLandInfo.w > 0.5) {
        float snow = smoothstep(0.25, 0.75, textureLod(tLandM, luv, 0.0).b * (0.4 + 0.9 * lying)) * lying;
        vec3 white = vec3(0.80, 0.83, 0.88);
        K = mix(K, K * (luma(white) / max(luma(alb), 0.04)) * vec3(0.96, 0.99, 1.06), snow);
        alb = mix(alb, white, snow);
    }
    t = landDist(luv);
    vec3 p = vec3(0.0, uCam.z, 0.0) + rd * t;
    float moonW = smoothstep(-6.0, -10.0, uSunEl);
    // (Lit land is held a little under the sky, as a photographer exposes: its colour stays rich.)
    // (By day the whole picture is exposed down for the sky (final.frag, `exposure`): the land is given some of it back.)
    vec3 light = mSunGround() * mix(0.70, 0.84, smoothstep(6.0, 28.0, uSunEl)) * (1.0 - moonW) + mMoonLight() * moonW;
    // The shadows of the low clouds, cast from where they stand in the picture. The cloud a sunbeam meets is often
    // outside the picture (overhead, or behind us): there the land gets what the sky as a whole takes from the Sun
    // (uSunPart.z: an overcast, or a cloud standing over the Sun just now). A Sun on the horizon shines in under
    // the clouds.
    float sh = 1.0;
    vec3 L = uLightDir;
    if (uCloudD.w > 0.5) {
        float taken = uSunPart.z * smoothstep(0.03, 0.12, L.y);
        if (L.y > 0.12) {
            vec3 q = p + L * ((1500.0 - p.y) / L.y);
            vec3 sp = viewPoint(normalize(q - vec3(0.0, uCam.z, 0.0)));
            if (sp.z > 0.0) {
                float fpx = 1.15 * uView.x, dx = sp.x - 0.5 * uView.x;
                float az = atan(dx / fpx) / DEG, el = atan((uCam.y - sp.y) / sqrt(fpx * fpx + dx * dx)) / DEG;
                float inside = smoothstep(SKYWIN_AZ, SKYWIN_AZ - 6.0, abs(az)) * smoothstep(SKYWIN_EL1, SKYWIN_EL1 - 8.0, el)
                    * smoothstep(0.12, 0.3, L.y);
                if (inside > 0.0) taken = mix(taken, layerAt(tCloud2, uCloudF2, uCloudD.z, sp.xy, 2.0).a, inside);
            }
        }
        sh = 1.0 - 0.85 * taken;
    }
    vec3 ambTop = mAmbTop(), ambLow = mAmbLow();
    // (At night the land is given what a long exposure finds in it by starlight: its forms, dim and blue.)
    vec3 amb = mix(ambLow, ambTop, 0.6) + vec3(0.034, 0.052, 0.105) * uNight;
    // (Under an overcast the light comes from the whole grey sky: even, and without the blue of an open one.)
    amb = mix(amb, vec3(luma(amb)) * 2.3, uSunPart.w);
    // (Skylight in the shade is held a little under what the sky gives: a photograph keeps its shadows.)
    vec3 land = alb * (S * light * sh + G * mGlow()) + K * amb * mix(0.78, 1.0, max(uNight, smoothstep(10.0, 0.0, uSunEl)));
    // (Lightning lights the land too, for its instant: coldly, and from above.)
    land += K * uFlash.w * vec3(0.16, 0.18, 0.22);
    // (0.14: the hour of colour is exposed down for its sky (final.frag, `exposure`); the land is given most of that
    // back, so that the place is still seen under the evening and not only its outline.)
    // (0.37: only while the Sun still shines on it. Once it is down the land has only the twilight sky's light.)
    land *= mix(1.0, 1.30, hourOfColour() * smoothstep(-1.0, 1.0, uSunEl));
    // (0.37, the owner on the ringing screen's sunset: the dunes stayed bright as the sky darkened) The land goes down
    // into the twilight with the Sun, towards a quarter by the Sun 8 degrees under, as far as the night's own long
    // exposure (uNight, above) has not yet taken over: deep night is as it was.
    // (0.37, again, the owner's coordinator on the sheets: at the Adhan of Maghrib, the Sun 1.6 under, sand and beach
    // still looked lit by day under a twilight sky.) The twilight's light is dim, and it comes from the whole sky, its
    // blue and violet with the glow low in the west: under it bright, coloured ground goes darker and greyer, warm
    // violet, a little under the glow of the horizon. Dark ground (forest, rock) changes little; snow goes violet.
    float dusk = smoothstep(0.5, -3.0, uSunEl) * (1.0 - uNight);
    land *= mix(mix(0.25, 1.0, smoothstep(-7.0, 1.0, uSunEl)), 1.0, uNight);
    // (0.37, the coordinator on the Fajr and Isha sheets: sand and beach were lit far brighter than a night sky could
    // light them.) Deep night keeps the land's forms, but dim.
    land *= mix(1.0, 0.50, uNight);
    land = mix(land, vec3(luma(land)) * vec3(1.02, 0.90, 1.08), 0.45 * dusk);
    // (22 December 2026, the coordinator against photographs of Gulf dunes after sunset) Sand in the afterglow is a pale
    // pinkish beige, about rgb 110 77 58 in them (red : green : blue as 1 : 0.70 : 0.52), not the dark brown the twilight
    // left it (about 72 44 25 at the Adhan of Maghrib): lifted and turned towards it, each pixel keeping its own value, so
    // the forms and ripples stay. Dunes only, from the Sun at the horizon to some degrees under, never at night.
    float sandGlow = step(uLand.x, 0.5) * smoothstep(2.0, -0.5, uSunEl) * smoothstep(-9.0, -4.0, uSunEl) * (1.0 - uNight);
    land = mix(land, vec3(luma(land)) * vec3(1.30, 0.92, 0.70) * 1.95, 0.75 * sandGlow);

    // The air between: far things fade into the colour of the air at the horizon (`hazeCol`).
    float tk = t * 0.001;
    float ya = uCam.z * 0.001, yb = max(p.y, 0.0) * 0.001;
    const float HH = 1.3;
    float layer = abs(yb - ya) > 1e-3 ? HH / (yb - ya) * (exp(-ya / HH) - exp(-yb / HH)) : exp(-ya / HH);
    // (0.14) Mist lies on the ground: it is some tens of metres deep, not the whole depth of the air. A far shore
    // stands in it; the line of sight to a mountain's flank leaves it at once. (0.13 spread it through all the air,
    // and the least mist took a far mountain away: the owner's "distant terrain just turns invisible".)
    const float HM = 0.07;
    float low = abs(yb - ya) > 1e-3 ? HM / (yb - ya) * (exp(-ya / HM) - exp(-yb / HM)) : exp(-ya / HM);
    float fog = 1.0 - exp(-tk * (0.006 + (0.022 + 0.024 * (uHaze - 1.0) + 0.06 * uAir.w) * layer + 0.5 * uAir.x * low));
    float glow = pow(saturate(dot(rd, uSunDir)), 8.0);
    vec3 airCol = mix(hazeCol * (1.0 + 0.35 * glow), amb, 0.26) * 0.93;
    land = mix(land, airCol, min(fog, 0.94) * 0.95);
    return vec4(land, A.a);
}

// ---- The water ----------------------------------------------------------------------------------------------------

// The slope of the water at a place (m), from a few trains of waves and the ripples of the wind. `t` is how far the eye
// is: waves too small to be seen from there are left out, and only roughen the reflection (`rough`: as the sea's look
// was tuned to; `smear`: how far, as a slope, the unseen waves spread what a pixel mirrors).
vec2 waterSlope(vec2 q, float t, float depth, out float rough, out float smear) {
    float wind = mix(0.20, 1.0, uWater.x);
    // What a pixel covers of the water there: so many metres across the view, and many times more along it (far
    // water is seen at a low angle). A wave is drawn only if a pixel can show it; one coming towards us is the first
    // to be lost, far off (drawn all the same it would flicker, in dashes of sky across the land's mirror image).
    float px0 = t / uCam.x;
    float squash = clamp(t / max(uLandInfo.y, 0.1), 1.0, 80.0);
    vec2 vdir = q / max(length(q), 1e-3);
    float px = px0 * sqrt(squash);
    vec2 g = vec2(0.0);
    float lost = 0.0, lost2 = 0.0;
    for (int i = 0; i < 7; i++) {
        float fi = float(i);
        float long0 = mix(38.0, 1.4, pow(fi / 6.0, 0.6));
        float lambda = long0 * mix(0.35, 1.0, uWater.x);
        float k = 2.0 * PI / lambda;
        // Each train comes in from its own quarter of the open sea, so their crests cross and never line up.
        float ang = 1.05 * sin(fi * 2.4 + 0.7) + 0.25 * sin(fi * 5.1);
        vec2 dir = vec2(sin(ang), -cos(ang));
        float amp = lambda * 0.0075 * wind;
        // (0.13: a wave is drawn once it is fifteen pixels long on the screen and not at all under six. Drawn at three
        // it was a ruling of lines one pixel high.)
        float seen = smoothstep(6.0, 15.0, lambda / (px0 * mix(1.0, squash, abs(dot(dir, vdir)))));
        // (No train is endless: each swells and dies away along its crests.)
        float group = 0.55 + 0.45 * sin(dot(q, vec2(dir.y, -dir.x)) * k * 0.13 + fi * 2.1) * sin(dot(q, dir) * k * 0.07 + fi);
        // (Its pace is the root of 9.8 k; the roughness's part of it is added up moment by moment in uWater.z, WaveClock:
        // times the whole clock, a change of the weather threw the waves on by hours of it.)
        float ph = dot(q, dir) * k - uWater.z * sqrt(9.8 * 2.0 * PI / long0) + fi * 1.7;
        float c = cos(ph), s1 = sin(ph);
        g += dir * (k * amp * c * (1.0 + 0.5 * s1)) * seen * group;
        lost += (1.0 - saturate(lambda / (px0 * mix(1.0, squash, abs(dot(dir, vdir))) * 3.0) - 0.5)) * k * amp;
        lost2 += (1.0 - seen * seen) * 0.5 * sq(k * amp * group);
    }
    // The wind's own ripples, at two sizes, drifting.
    const float e = 0.004;
    // (Seen by the pixel's long side, along the view: by its mean size they were kept where a pixel held several of
    // them from front to back, and made a ruling of fine lines on far water.)
    float seenRmean = saturate(1.6 / (px * 5.0) - 0.4);
    px = px0 * squash;
    float seenR = saturate(1.6 / (px * 5.0) - 0.4);
    // (depth: how far the water lies under the eye: how fast q moves from pixel to pixel, planeD.)
    vec4 dq = planeD(q, depth);
    vec2 rq = q * 0.043 + vec2(uTime * 0.021, uTime * 0.013);
    vec2 rx = dq.xy * 0.043, ry = dq.zw * 0.043;
    float n0 = textureGrad(tNoise2D, rq, rx, ry).g, nx = textureGrad(tNoise2D, rq + vec2(e, 0.0), rx, ry).g, nz = textureGrad(tNoise2D, rq + vec2(0.0, e), rx, ry).g;
    g += vec2(nx - n0, nz - n0) / e * 0.011 * wind * seenR;
    float seenS = saturate(0.45 / (px * 5.0) - 0.4);
    vec2 sq = q.yx * 0.17 + vec2(-uTime * 0.034, uTime * 0.027);
    vec2 sx = dq.yx * 0.17, sy = dq.wz * 0.17;
    float m0 = textureGrad(tNoise2D, sq, sx, sy).r, mx = textureGrad(tNoise2D, sq + vec2(e, 0.0), sx, sy).r, mz = textureGrad(tNoise2D, sq + vec2(0.0, e), sx, sy).r;
    g += vec2(mz - m0, mx - m0) / e * 0.0045 * wind * seenS;
    rough = saturate(0.015 + lost * 0.9 + (1.0 - seenRmean) * 0.08 * wind);
    float unR = (1.0 - seenR) * 0.040 * wind, unS = (1.0 - seenS) * 0.020 * wind;
    smear = sqrt(lost2 + unR * unR + unS * unS);
    return g;
}

// ---- A beach ------------------------------------------------------------------------------------------------------
//
// Where a scenery is a beach (uShore), the sea comes in on it: lines of swell that steepen, break into foam and run up
// the sand as a thin sheet, which slides back and leaves the sand wet. Everything is worked out from where a place
// lies across the shore and from the beach's own height there (the land's picture knows how far every pixel is).

uniform vec4 uShore;      // how far ahead of the eye the sea's mean edge lies in the middle of the view (m; 0 = no beach),
                          // how much further per metre to the right, the beach's slope, the bed's slope
const float WAVE_L = 13.0;     // metres from one wave to the next
const float WAVE_T = 7.0;      // seconds from one wave to the next

// Metres seaward of the sea's mean edge, and metres along it, for a place (m, the eye at the origin).
float shoreS(vec2 q) { return (q.y - uShore.x - uShore.y * q.x) / sqrt(1.0 + uShore.y * uShore.y); }
float shoreA(vec2 q) { return (q.x + uShore.y * q.y) / sqrt(1.0 + uShore.y * uShore.y); }
// (0.35) How those two change for a step v of the place (a step of planeD): along, seaward.
vec2 shoreD(vec2 v) { return vec2(v.x + uShore.y * v.y, v.y - uShore.y * v.x) / sqrt(1.0 + uShore.y * uShore.y); }

// The waves' clock at a place along the shore, in waves: whole numbers as a front reaches the sea's mean edge there.
// (No front is straight: it lags and leads along the shore.) da: how a changes from pixel to pixel (across, down).
float waveClock(float a, vec2 da) {
    float wob = (textureGrad(tNoise2D, vec2(a / 90.0, 0.37), vec2(da.x / 90.0, 0.0), vec2(da.y / 90.0, 0.0)).r - 0.5) * 0.9
              + (textureGrad(tNoise2D, vec2(a / 23.0, 0.71), vec2(da.x / 23.0, 0.0), vec2(da.y / 23.0, 0.0)).g - 0.5) * 0.22;
    return uTime / WAVE_T + wob;
}

// How large wave number n is at a place along the shore: no two alike, none the same all along. 0.75..1.25.
float waveSize(float a, float n) { return 1.0 + 0.25 * sin(n * 2.39996 + a * 0.085 + 1.3 * sin(n * 1.71)); }

// How high the swell stands s metres out: low on the open sea, rising as the bed shelves, spent after it has broken.
float waveHigh(float s) {
    return (0.12 + 0.50 * smoothstep(120.0, 46.0, s) - 0.44 * smoothstep(46.0, 4.0, s)) * smoothstep(320.0, 130.0, s) * smoothstep(-1.0, 3.0, s);
}

// How wide a wave's face is (m): a broad swell far out, steep where it is about to break.
float waveFace(float s) { return mix(0.9, 3.0, smoothstep(48.0, 120.0, s)); }

// The height of the water over the sea's level, s metres out, on the clock c (waveClock) of that stretch of shore.
// d: metres seaward of the nearest crest (negative on its face, which looks at the shore); size: that wave's.
float swell(float s, float a, float c, out float d, out float size) {
    float ph = s / WAVE_L + c;
    float n = floor(ph + 0.5);
    d = (ph - n) * WAVE_L;
    size = waveSize(a, n);
    float w = d < 0.0 ? waveFace(s) : 3.2;
    return waveHigh(s) * size * exp(-sq(d / w));
}

// How far up the sand wave n runs at its furthest (m from where the sheet starts): each wave its own, and in lobes
// along the shore, so the sheet's edge is scalloped.
float waveReach(float a, float n, vec2 da) {
    float lobe = textureGrad(tNoise2D, vec2(a / 41.0 + n * 0.61, 0.53 + n * 0.17), vec2(da.x / 41.0, 0.0), vec2(da.y / 41.0, 0.0)).r;
    return 4.6 * waveSize(a, n) * (0.55 + 0.90 * lobe);
}

// How far up the sand (m landward of the mean edge) the sheet of water reaches now.
float runUp(float a, float c, vec2 da) {
    float f = fract(c);
    // It rushes up as the wave arrives and slides back more slowly.
    float up = smoothstep(0.0, 0.20, f) * (1.0 - smoothstep(0.28, 0.95, f));
    return -0.7 + up * waveReach(a, floor(c), da);
}

void main() {
    vec2 vp = viewPx();
    vec3 rd = viewRay(vp);
    // (The air in front of a far mountain has the colour of the air at the horizon, not of the sky behind the
    // mountain: taking the sky behind it, as 0.13 did, a mountain in haze was painted in exactly the colour of what
    // it stood against, and was gone.)
    // Nor is it quite the horizon's own colour: that is the colour of all the air there is, whitened and warmed by
    // its depth, and the few miles of air in front of a mountain are bluer. So: the horizon's colour and the sky's
    // a few degrees up, at fixed heights (not the pixel's own).
    vec3 hazeCol = mix(skyAt(vec2(vp.x, uCam.y - 0.012 * uView.y)), skyAt(vec2(vp.x, uCam.y - 0.065 * uView.y)), 0.6);
    float sunShows = mix(0.04, 1.0, cloudGap(uSunDir));

    vec3 col = heavens(rd, vp, 0.0, sunShows);
    if (uBolt.z > 0.0) col += bolt(rd);
    // Birds, between us and the clouds: dark against the sky, a little of its light on them.
    float bird = birds(vp);
    if (bird > 0.0) col = mix(col, mAmbTop() * 0.10 + hazeCol * 0.04, bird * 0.9);

    vec2 luv = landUv(vp);
    // (0.32) Past the picture's last row (a screen taller for its width than the rendered frame reaches: 1.47 widths
    // under the horizon; a foldable's cover screen, a short sky over a long page, split screen) the rows are read back
    // up from it, mirrored, as more ground: until 0.31 its last row was read for every row beyond it, a band of the
    // land stretched down to the foot of the screen under the glass (the owner, 29 November 2026: "on the very bottom
    // of the screen ... it seems to be vertically stretching the scenery"). LandFrameTest.
    if (luv.y > 1.0) luv.y = max(2.0 - luv.y, 0.0005);
    // Grass and leaves stir: the picture is looked up a hair's breadth aside, by the wind.
    // (The mask's red: 1 where the land lies under water; less where it is only wet, as sand is near the sea's edge.)
    float water = 0.0;
    if (uLandInfo.w > 0.5 && luv.y > 0.0) {
        vec3 m = textureLod(tLandM, vec2(luv.x, min(luv.y, 0.9995)), 0.0).rgb;
        water = m.r * step(0.001, uLandInfo.y);
        float gust = sin(uTime * 1.7 + vp.x * 0.021 + vp.y * 0.013) * 0.6 + sin(uTime * 2.9 + vp.x * 0.047 - vp.y * 0.031) * 0.4;
        luv.x += m.g * gust * (0.35 + 1.2 * uAir.z) / uView.x * (1.0 - step(0.5, water));
    }
    float t;
    vec4 land = landAt(luv, rd, hazeCol, t);

    // On a beach the sea's edge is alive: what is under the sheet of water now, what it has just left wet.
    float foam = 0.0, damp = 0.0;
    bool beach = uShore.x > 0.0 && uLandInfo.y > 0.0 && rd.y < -0.0005;
    float shoreK = sqrt(1.0 + uShore.y * uShore.y);
    float across = (rd.z - uShore.y * rd.x) / shoreK;      // metres seaward per metre along this ray
    float s0 = -uShore.x / shoreK;                         // where the eye stands (landward: negative)
    if (beach) {
        float h = uLandInfo.y;
        float ts = land.a > 0.5 ? landDistSmooth(vec2(luv.x, min(luv.y, 0.9995))) : h / -rd.y;
        float zb = land.a > 0.5 ? h + rd.y * ts : -50.0;                     // the ground's height over the sea's level
        // The beach's face and the bed are planes that meet at the sea's mean edge. Where the picture's ground lies
        // on them, the plane itself is used: exact, so the water's edge is a clean line, not the picture's samples.
        float denF = -rd.y - across * uShore.z, denB = -rd.y - across * uShore.w;
        if (denF > 1e-5) {
            float tp = (h + s0 * uShore.z) / denF;
            float zp = h + rd.y * tp;
            if (zp >= 0.0 && zp < 0.80 && zb - zp < 0.25 + 0.004 * tp) { zb = zp; ts = tp; }
        }
        if (denB > 1e-5) {
            float tp = (h + s0 * uShore.w) / denB;
            float zp = h + rd.y * tp;
            if (zp < 0.0 && zp > -0.6 && zb - zp < 0.25 + 0.004 * tp) { zb = zp; ts = tp; }
        }
        vec2 qg = rd.xz * ts;
        vec4 dg = planeD(qg, -rd.y * ts);
        vec2 gx = shoreD(dg.xy), gy = shoreD(dg.zw);       // (along and seaward, a pixel across; a pixel down)
        vec2 dag = vec2(gx.x, gy.x);
        float ag = shoreA(qg);
        float cg = waveClock(ag, dag);
        float f0 = fract(cg);
        float df = runUp(ag, cg, dag) * uShore.z - zb;                            // water over the sand here (m)
        if (df > 0.0) {
            water = mix(0.80, 1.0, smoothstep(0.04, 0.35, df));
            damp = 1.0;
            // The sheet's edge: a line of foam while it runs up; lace left on the water as it thins and slides back.
            float adv = 1.0 - smoothstep(0.18, 0.42, f0);
            vec2 lq = vec2(ag * 0.7, shoreS(qg) * 1.2);
            vec2 lx = gx * vec2(0.7, 1.2), ly = gy * vec2(0.7, 1.2);
            float lace = textureGrad(tNoise2D, lq * 0.55 + vec2(0.0, uTime * 0.03), lx * 0.55, ly * 0.55).b * 0.45 + textureGrad(tNoise2D, lq * 1.7, lx * 1.7, ly * 1.7).b * 0.33
                       + textureGrad(tNoise2D, lq * 5.3, lx * 5.3, ly * 5.3).b * 0.22;
            foam = smoothstep(0.050, 0.006, df) * (0.35 + 0.65 * adv);
            foam = max(foam, smoothstep(0.46, 0.70, lace + 0.32 * adv) * smoothstep(0.24, 0.0, df) * (0.40 + 0.60 * adv));
        } else {
            // Sand the sheet has just left shines with a film of water and mirrors the sky; the film sinks away
            // before the next wave. As high as the largest waves reach the sand stays damp and dark.
            float n0 = floor(cg);
            float reach = (-0.7 + waveReach(ag, n0, dag)) * uShore.z, last = (-0.7 + waveReach(ag, n0 - 1.0, dag)) * uShore.z;
            float fresh = smoothstep(reach + 0.015, reach - 0.05, zb) * smoothstep(0.12, 0.25, f0) * (1.0 - 0.55 * smoothstep(0.3, 1.0, f0));
            float old = smoothstep(last + 0.015, last - 0.05, zb) * mix(0.45, 0.28, f0);
            float top = 6.5 * uShore.z;
            damp = smoothstep(top + 0.05, top - 0.10, zb);
            water = 0.78 * max(max(fresh, old), 0.30 * damp);
            // Where the last wave turned back it left a thin line of foam on the sand.
            float mark = smoothstep(0.014, 0.0, abs(zb - last - 0.004)) * smoothstep(0.30, 0.55, textureGrad(tNoise2D, qg * 0.9, dg.xy * 0.9, dg.zw * 0.9).b);
            foam = 0.34 * mark * (1.0 - 0.6 * f0);
        }
    }

    if (water > 0.03 && rd.y < -0.0005) {
        // Still or ruffled water: it mirrors the sky and the land beyond it, and shows its bed through the shallows.
        // Wet sand does the same, more faintly, and nothing moves on it.
        float sea = smoothstep(0.80, 0.98, water);
        float h = uLandInfo.y;
        float tw = h / -rd.y;
        float swellSlope = 0.0, crestD = 0.0, crestSize = 1.0, ss = 0.0, chop = 0.0;
        if (beach && sea > 0.0) {
            // The swell has height: the ray is walked down onto it, so a wave shows its face and hides what is
            // behind it. (The clock is taken where the ray would meet a level sea; it changes slowly along the shore.)
            vec2 qp = rd.xz * tw;
            vec4 dp = planeD(qp, h);
            float aw = shoreA(qp), cw = waveClock(aw, vec2(shoreD(dp.xy).x, shoreD(dp.zw).x)), sp = shoreS(qp);
            float bound = 0.16 + 0.80 * smoothstep(200.0, 110.0, sp);
            float t0 = max((h - bound) / -rd.y, 0.0);
            float dt = (tw - t0) / 14.0;
            float ta = tw - dt, tb = tw, dd, sz;
            for (int i = 1; i <= 14; i++) {
                float tt = t0 + dt * float(i);
                if (h + rd.y * tt < swell(s0 + across * tt, aw, cw, dd, sz)) { ta = tt - dt; tb = tt; break; }
            }
            for (int i = 0; i < 5; i++) {
                float tm = 0.5 * (ta + tb);
                if (h + rd.y * tm < swell(s0 + across * tm, aw, cw, dd, sz)) tb = tm; else ta = tm;
            }
            tw = tb;
            ss = s0 + across * tw;
            swell(ss, aw, cw, crestD, crestSize);
            swellSlope = (swell(ss + 0.08, aw, cw, dd, sz) - swell(ss - 0.08, aw, cw, dd, sz)) / 0.16;
        }
        vec2 q = rd.xz * tw;
        float rough;
        float smear;
        vec2 sl = waterSlope(q, tw, -rd.y * tw, rough, smear);
        vec4 dq = planeD(q, -rd.y * tw);
        // (Where the water is only a film over the sand there is no room for a wave.)
        sl *= (smoothstep(0.0, 0.5, max(t - tw, 0.0) * -rd.y) * 0.85 + 0.15) * sea;
        // (The thin sheet on the sand is never glass: it shivers, and breaks the Sun in it into glints.)
        if (beach) sl += (textureGrad(tNoise2D, q * 2.3 + vec2(uTime * 0.05, 0.0), dq.xy * 2.3, dq.zw * 2.3).rg - 0.5) * 0.07 * smoothstep(0.55, 0.80, water) * (1.0 - 0.6 * sea);
        if (beach && sea > 0.0) {
            sl += normalize(vec2(-uShore.y, 1.0)) * swellSlope * sea;
            // A wave breaks where the water is too shallow for it (the large ones further out): its face turns white
            // and tumbles, and the foam it makes trails behind it, thinning.
            float breakS = 44.0 + 30.0 * (crestSize - 1.0);
            float broken = smoothstep(breakS + 3.0, breakS - 3.0, ss) * smoothstep(-1.0, 2.5, ss);
            // Foam is made of bubbles in patches and streaks drawn out along the wave: where it is, it is white; between,
            // the water shows. (bn: a pattern of it, 0..1, evenly spread; streaked along the shore.)
            vec2 bq = vec2(shoreA(q) * 0.42, ss);
            vec2 bx = shoreD(dq.xy) * vec2(0.42, 1.0), by = shoreD(dq.zw) * vec2(0.42, 1.0);
            float bub = textureGrad(tNoise2D, bq * 0.11 + vec2(uTime * 0.012, 0.0), bx * 0.11, by * 0.11).b * 0.40
                      + textureGrad(tNoise2D, bq * 0.33 + vec2(0.0, uTime * 0.04), bx * 0.33, by * 0.33).b * 0.35
                      + textureGrad(tNoise2D, bq * 1.1 - vec2(uTime * 0.02, 0.0), bx * 1.1, by * 1.1).b * 0.25;
            float bn = saturate((bub - 0.5) * 3.4 + 0.5);
            float wf = waveFace(ss);
            float front = crestD < 0.0 ? smoothstep(-1.7 * wf, -0.7 * wf, crestD) * (0.80 + 0.20 * bn)
                                       : smoothstep(1.2, 0.0, crestD);
            float behind = crestD >= 0.0 ? crestD : crestD + WAVE_L;
            float cover = 0.92 * exp(-behind / 3.2);
            float churn = smoothstep(1.0 - cover - 0.07, 1.0 - cover + 0.07, bn) * (0.55 + 0.45 * exp(-behind / 5.0));
            foam = max(foam, broken * max(front, churn) * sea);
            // Just before it breaks its crest whitens and begins to spill.
            foam = max(foam, 0.65 * smoothstep(breakS + 9.0, breakS + 3.0, ss) * (1.0 - broken) * smoothstep(0.55, 0.0, abs(crestD + 0.1))
                       * smoothstep(0.35, 0.7, bn) * sea);
            // Old foam, in thin streaks, drifting in the shallows between one wave and the next.
            foam = max(foam, 0.45 * smoothstep(34.0, 4.0, ss) * smoothstep(0.80, 0.90, bn) * sea);
            // The water of the surf is churned and choppy: it mirrors less, and shows its own green.
            chop = 0.16 * smoothstep(70.0, 25.0, ss) * smoothstep(-1.0, 4.0, ss) * sea;
        }
        vec3 n = normalize(vec3(-sl.x, 1.0, -sl.y));
        vec3 r = reflect(rd, n);
        r.y = abs(r.y) + 0.002;
        r = normalize(r);
        // Waves too small or too far off to be seen each for itself still tilt the water. So what a sea mirrors far off is
        // not the horizon but the sky well above it, and it mirrors less of it than glass would: a sea is darker and
        // bluer than the sky that stands over it, and the horizon is a line. (The Sun's road keeps its true place.)
        float sig = rough * sea + chop;
        vec3 rs = normalize(vec3(r.x, r.y + 0.9 * sig * length(r.xz), r.z));
        vec3 rp = viewPoint(rs);
        vec2 rvp = clamp(rp.xy, vec2(0.0), vec2(uView.x, uCam.y));
        vec3 refl = heavens(rs, rvp, 1.0, 0.0);
        // The Sun in the water. Near us each wave throws its own glint. Far off a pixel holds many waves: there the
        // Sun's road is their sum, the light of all the facets that happen to be turned right (drawn wave by wave it
        // would be a flicker of white dashes).
        float many = max(saturate(sig / 0.10), smoothstep(10.0, 40.0, tw / max(h, 0.1)));
        refl += sunLight(r, sunShows) * (1.0 - many);
        if (many > 0.0 && uSunDir.y > 0.0) {
            vec3 hv = normalize(uSunDir - rd);
            vec2 need = hv.xz / max(hv.y, 0.05);
            float s2 = max(sig * sig, 0.0025);
            float turned = exp(-dot(need, need) / (2.0 * s2)) / (6.2832 * s2);
            refl += mSunDisc() * sunShows * 5.7e-4 * turned / (4.0 * max(-rd.y, 0.02) * pow(max(hv.y, 0.05), 4.0))
                    * many * smoothstep(-1.10, -0.80, uSunEl);
        }
        // The land beyond, mirrored: a thing at distance D is seen in the water 2h/D lower than a far thing would be.
        // (0.13) A pixel of water is never one facet. The height it mirrors wanders within the pixel (by as much as
        // the next row's facet differs from this one) and by the ripples too small to be seen each for itself: so
        // the mirror is asked at several heights across that spread, and the land's image is as strong as the share
        // of them that found land. (Asked once, the image of a treeline was all there or not there, pixel by pixel:
        // hard dashes of sky across it, and stair steps along its edges.)
        float lenxz = max(length(r.xz), 1e-4);
        float te = r.y / lenxz;
        vec3 rd1 = viewRay(vp + vec2(0.0, uView.y / uRes.y));
        float tw1 = h / max(-rd1.y, 5.0e-4), rough1, smear1;
        vec2 sl1 = waterSlope(rd1.xz * tw1, tw1, h, rough1, smear1) * (smoothstep(0.0, 0.5, max(t - tw1, 0.0) * -rd1.y) * 0.85 + 0.15) * sea;
        vec3 r1 = reflect(rd1, normalize(vec3(-sl1.x, 1.0, -sl1.y)));
        float te1 = (abs(r1.y) + 0.002) / max(length(r1.xz), 1e-4);
        float spread = sqrt(sq(0.5 * (te1 - te)) + sq(0.75 * smear * sea + 0.5 * chop)) + 1.0e-4;
        // (Four heights across the spread, each read from a copy of the land's picture as soft as the step between
        // them: a smooth share, with no grain.)
        float lod = log2(max(0.5 * spread * uCam.x * uLandFrame.x / uView.x, 1.0));
        float cov = 0.0, best = 0.0;
        vec2 hit = vec2(-1.0);
        for (int i = 0; i < 4; i++) {
            float tei = te + ((float(i) + 0.5) * 0.5 - 1.0) * spread;
            float D = 3000.0;
            vec2 uvi = vec2(-1.0), uv0 = vec2(-1.0);
            bool on = false;
            for (int k = 0; k < 2; k++) {
                vec3 dd = normalize(vec3(r.x, (tei - 2.0 * h / D) * lenxz, r.z));
                uvi = landUv(viewPoint(dd).xy);
                // (0.35) Near the screen's sides a ripple turns the mirrored ray a few pixels past the picture's edge:
                // the land there is taken to go on as it is at the edge. Until 0.34 such a ray found no land, and the
                // bright sky stood in the water instead of the shore's dark image, in ragged lines along both sides of
                // the screen that came and went with the ripples (the owner, 7 December 2026).
                uvi.x = clamp(uvi.x, 0.0005, 0.9995);
                if (k == 0) uv0 = uvi;
                on = uvi.y > 0.0 && uvi.y < 1.0;
                if (!on) break;
                D = max(landDist(uvi) * length(dd.xz), tw + 1.0);
                if (D > 800.0) break;                 // (so far off that it lies where a far thing would)
            }
            if (!on) continue;
            float ai = textureLod(tLandA, uvi, lod).a;
            if (uLandInfo.w > 0.5) {
                float wet = textureLod(tLandM, uvi, lod).r;
                // (A ray that leaves the water nearly level meets the far shore at its foot. The search can end on
                // the water in front of that shore instead: then what it found first, taking the shore for far off,
                // is right.)
                if (wet >= 0.5) { uvi = uv0; ai = textureLod(tLandA, uvi, lod).a; wet = textureLod(tLandM, uvi, lod).r; }
                ai *= 1.0 - wet;
            }
            cov += ai;
            if (ai > best + 0.05) { best = ai; hit = uvi; }
        }
        if (hit.y > 0.0) {
            float mt;
            vec4 ml = landAt(hit, r, hazeCol, mt);
            refl = mix(refl, ml.rgb, min(cov * 0.25, 1.0) * smoothstep(0.0, 0.5, ml.a));
        }
        float fres = 0.02 + 0.98 * pow(1.0 - saturate(dot(-rd, n)), 5.0 * exp(-2.69 * sig)) / (1.0 + 22.7 * pow(sig, 1.5));
        // What lies under: the bed, dimmed and coloured by the depth of water over it.
        float depth = max(t - tw, 0.0) * -rd.y;
        vec3 deep = mix(vec3(0.010, 0.045, 0.060), vec3(0.020, 0.090, 0.085), uWater.y) * (mAmbTop() * 2.0 + mSunGround() * max(uSunTrue.y, 0.0));
        vec3 under;
        if (beach) {
            // Over pale sand the sea is green and clear: water takes the red out of the light first. Sand that is
            // wet is darker than dry sand.
            vec3 through = exp(-depth * vec3(0.90, 0.22, 0.17) * mix(1.6, 0.7, uWater.y));
            vec3 sand = land.rgb * mix(1.0, 0.62, saturate(max(water * 1.28, 0.75 * damp))) * mix(vec3(1.0), vec3(1.0, 0.95, 0.88), damp);
            // (Deep water has a colour of its own: the blue that the sea sends back up.)
            vec3 body = mix(vec3(0.004, 0.034, 0.072), vec3(0.006, 0.058, 0.105), uWater.y) * (mAmbTop() * 2.0 + mSunGround() * max(uSunTrue.y, 0.0));
            under = mix(sand, land.rgb * land.a * through * 0.85 + body * 1.6 * (1.0 - through.g), sea);
            col = mix(under, refl, fres * mix(min(1.0, water * 1.25), 1.0, sea));
        } else {
            under = mix(land.rgb, mix(deep, land.rgb, exp(-depth * mix(1.6, 0.45, uWater.y)) * land.a), sea);
            col = mix(under, refl, fres * mix(0.78 * water, 1.0, sea));
        }
    } else {
        col = mix(col, land.rgb, land.a);
    }
    if (foam > 0.003) {
        // Foam is white and dull: it takes the light as snow would.
        float moonF = smoothstep(-6.0, -10.0, uSunEl);
        vec3 lit = mSunGround() * 0.70 * (0.30 + 0.70 * saturate(uLightDir.y * 2.5)) * (1.0 - moonF) + mMoonLight() * moonF
                 + mix(mAmbLow(), mAmbTop(), 0.6) + mGlow() * 0.6 + vec3(0.034, 0.052, 0.105) * uNight;
        col = mix(col, 0.80 * lit, saturate(foam) * 0.92);
    }

    // Fog (0.14: the owner, "early in the morning, you might have fog"). A shallow fog, the kind a still night
    // leaves on water and in hollows: it lies on the water where the scenery has water, else on the ground at the
    // eye's foot, a few tens of metres deep. Along the ground the sight runs out in a few hundred metres; a tree
    // top, a hill, a mountain stand out of it, the upper sky is clear over it, and from a hill above a lake it is a
    // white sea in the valley. Towards the low Sun it glows with the Sun's colour.
    if (uFog.x > 0.003) {
        // (How far the thing seen is: the land, or the water's surface in front of its bed.)
        // (0.18: the distance read smoothly between the texels of the land's distance picture, which has half the
        // picture's sharpness: read texel by texel, the fog's edge round a near tree went in steps.)
        float seen = t < 1.9e5 ? landDistSmooth(vec2(luv.x, min(luv.y, 0.9995))) : t;
        if (water > 0.03 && rd.y < -0.0005) seen = min(seen, mix(t, uLandInfo.y / -rd.y, smoothstep(0.80, 0.98, water)));
        float ya = (uLandInfo.y > 0.001 ? uLandInfo.y : uCam.z) * 0.001;          // the eye over the fog's floor, km
        // (Deeper where it is looked down on from high above: a valley's fog, not a meadow's.)
        float HF = clamp(ya * 0.35, 0.022, 0.07);
        float banks = 0.0;
        float depth = fogDepth(rd, seen, ya, HF, banks);
        // (0.18) A pixel the land's outline only partly covers (a tree's edge, a far crest) is that much sky, and the
        // sky's share of it has the fog of the sky: with the fog of the land alone, the edges of trees stood in a
        // fog as dark specks.
        if (land.a < 0.999 && t < 1.9e5) { float bs; depth = mix(fogDepth(rd, 2.0e5, ya, HF, bs), depth, land.a); }
        // (Water mirrors the fog that lies on it: what a ripple far off reflects left it nearly level, through the
        // whole length of the fog; near the eye it mirrors the clear sky overhead. Without this the lake lay dark
        // and sharp under a bright fog, with a line between them.)
        if (water > 0.03 && rd.y < -0.0005) depth += smoothstep(0.80, 0.98, water) * 3.4 * uFog.x * banks * HF / max(-rd.y, 0.004) * 0.8;
        float thick = 1.0 - exp(-depth);
        float moonF = smoothstep(-6.0, -10.0, uSunEl);
        vec3 ambF = mix(mAmbLow(), mAmbTop(), 0.5) + vec3(0.034, 0.052, 0.105) * uNight;
        float towards = pow(saturate(dot(rd, uSunDir)), 5.0);
        vec3 fogCol = ambF * 1.25 + mSunGround() * (0.30 + 1.1 * towards) * (1.0 - moonF) * smoothstep(-3.0, 2.0, uSunEl)
                    + mGlow() * (0.2 + 0.7 * towards) + mMoonLight() * moonF * 0.5;
        col = mix(col, fogCol, min(thick, 0.985));
        // (0.18) The Sun shows through a morning fog as a pale disc, as photographs of a fog at sunrise show it: over
        // the sea, where the line of sight to a rising Sun runs kilometres through the fog, the disc was put out
        // entirely, and the Sun was gone from the sky at Shuruq. (Where land stands in front of it, it stays hidden.)
        if (land.a < 0.5 && uSunEl > -1.1) {
            float sd = acos(clamp(dot(rd, uSunDir), -1.0, 1.0)) / 0.00945;   // (the disc's R above)
            if (sd < 1.0) col += mSunDisc() * smoothstep(1.0, 0.86, sd) * smoothstep(-1.10, -0.80, uSunEl) * sunShows
                * max(exp(-0.3 * depth) - (1.0 - min(thick, 0.985)), 0.0) * (1.0 - land.a);
        }
    }

    // Rain here. What is far off stands behind more of it: the land fades into a grey veil with its distance (a wood
    // across a lake is a shape, a far ridge is gone), as rain is seen in a photograph. In front of that, the drops
    // near the eye: short fine streaks, slanted by the wind, of several sizes for their several distances. Where
    // snow lies it is cold enough to fall as snow: flakes large and soft near the eye, small far off, swaying down.
    if (uAir.y > 0.01) {
        vec3 veil = mix(hazeCol, vec3(luma(hazeCol)), 0.75) * 0.92;
        // (0.14: a far ridge fades to a shape, it does not go: in a light rain it is still there, and in the
        // heaviest a third of it is left.)
        float far = land.a > 0.5 ? 1.0 - exp(-t * sq(uAir.y) / 2500.0) : 0.45 * uAir.y;
        col = mix(col, veil, clamp(far, 0.0, 0.68) * (1.0 - 0.5 * foam));
        vec2 rp = vp / uView.x;
        float streaks = 0.0;
        bool snowing = uLand.z > 0.5;
        for (int i = 0; i < 5; i++) {
            float fi = float(i);
            if (snowing) {
                float sc = 11.0 + fi * fi * 5.5;
                vec2 q = vec2(rp.x * sc + 0.8 * sin(rp.y * 5.0 + uTime * 0.45 + fi * 2.1) + uTime * (0.12 + 0.5 * uFog.y), rp.y * sc - uTime * (1.5 - fi * 0.18));
                vec2 cell = floor(q);
                vec2 f = fract(q) - 0.5 - (hash22(cell + fi * 9.1) - 0.5) * 0.6;
                float size = mix(0.10, 0.19, hash12(cell + fi * 3.7));
                streaks += step(0.80, hash12(cell + fi * 17.0)) * smoothstep(size, size * 0.25, length(f)) * (0.62 - fi * 0.09);
            } else {
                float sc = 15.0 + fi * 13.0;
                float lean = 0.10 + 0.22 * uAir.z + 0.03 * sin(uTime * 0.7 + fi);
                vec2 q = vec2(rp.x * sc + rp.y * sc * lean, rp.y * (3.2 + fi * 1.1) + uTime * (2.6 + fi * 0.7));
                float r = hash12(floor(q) + fi * 17.0);
                float x = abs(fract(q.x) - 0.5 - (r - 0.5) * 0.5);
                float len = fract(q.y);
                streaks += step(0.66, r) * smoothstep(0.05, 0.0, x) * smoothstep(0.0, 0.25, len) * smoothstep(0.75, 0.40, len) * (0.34 - fi * 0.045);
            }
        }
        col = mix(col, col + (mAmbTop() + mSunGround() * 0.1) * (snowing ? 0.9 : 0.55), streaks * uAir.y);
    }

    // (Nothing in the picture is brighter than a half-float can hold, whatever a driver does with the Sun.)
    o = vec4(clamp(col, 0.0, 200.0), 1.0);
}
