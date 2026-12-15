// Noor real sky (0.11): what every pass shares. GLSL ES 3.00; the design bench (tools/sky3d) compiles these very files.
//
// Space: x right, y up, z forward (into the picture), kilometres for the sky and the clouds, metres for the land.
// The camera never moves: it stands uCam.z metres above the ground looking level along +z; the horizon lies uCam.y
// pixels from the top of the view.

#define PI 3.14159265359
#define DEG 0.01745329252
// The window of the sky each layer of cloud is drawn into (layer.frag) and read from (scene.frag): degrees to either
// side of the view's middle, and from how far under the horizon to how far over it.
#define SKYWIN_AZ 26.0
#define SKYWIN_EL0 -1.0
#define SKYWIN_EL1 40.0
// (0.37) From SKYWIN_GO - 3 to SKYWIN_EL1 - 1 each layer passes into a deck of its own kind of cloud, made, that goes
// on to the zenith (scene.frag's deckAt, stars.vert's gap): the ringing screen's low horizon shows the sky to some 53
// degrees. DECK_*: noise tiles to a unit of the layer's height (the size of its clouds overhead); DECK_THIN: how much
// of the low deck is left by 54 degrees.
#define SKYWIN_GO 34.0
#define DECK_LOW 0.60
#define DECK_MID 0.35
#define DECK_HIGH 0.22
#define DECK_THIN 0.35
// (The high veil's deck comes in lower, from here to 10 degrees higher: scene.frag's layerAt.)
#define DECK_HIGH_GO 20.0
// How many degrees of sky a set of clouds takes on its way, from one seam to the next (SkyDirector.PITCH).
#define SKY_PITCH 64.0

uniform vec2 uRes;        // size of the target this pass draws into, px
uniform vec2 uView;       // size of the whole scene on screen, px
uniform float uTime;      // seconds, for drift and shimmer
uniform int uFrame;       // counts cloud updates
uniform vec4 uCam;        // focal length (px), horizon (px from the top), eye height (m), 1 = mirrored (right to left)
uniform vec3 uSunDir;     // where the Sun is drawn
uniform vec3 uLightDir;   // where sunlight (or, at night, moonlight) falls from
uniform vec3 uSunTrue;    // the Sun at its true elevation, at the drawn azimuth: what the air does to its light
uniform float uSunEl;     // true elevation, degrees
uniform vec4 uMoon;       // direction it is drawn in (xyz), how much of it is lit (w)
uniform vec4 uMoonLit;    // sunlight's direction in the moon's own frame (xyz), how visible it is (w)
uniform float uNight;     // 0 by day, 1 when the last twilight has gone
uniform float uHaze;      // 1 = clean air; more for dust and humid haze

float saturate(float x) { return clamp(x, 0.0, 1.0); }
float remap(float v, float a, float b, float c, float d) { return c + (v - a) / (b - a) * (d - c); }
float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
float sq(float x) { return x * x; }

// Position in the view, px from the top-left corner, for a fragment of a pass of any size.
vec2 viewPx() {
    vec2 p = gl_FragCoord.xy * (uView / uRes);
    return vec2(p.x, uView.y - p.y);
}

// The direction seen at a point of the view. The camera looks level, with its lens shifted (as a view camera's) so
// that the horizon lies uCam.y pixels from the top: upright things stay upright, and the land, which is a picture
// rendered through the same lens (tools/scenery), only has to be slid to the horizon's row.
vec3 viewRay(vec2 vp) {
    float x = vp.x - 0.5 * uView.x;
    if (uCam.w > 0.5) x = -x;
    return normalize(vec3(x, uCam.y - vp.y, uCam.x));
}

// Where a direction falls in the view (px from the top-left); z < 0 when it is behind the camera.
vec3 viewPoint(vec3 dir) {
    float k = uCam.x / max(dir.z, 1e-4);
    float x = dir.x * k;
    if (uCam.w > 0.5) x = -x;
    return vec3(0.5 * uView.x + x, uCam.y - dir.y * k, dir.z);
}

// The land's picture: its width and the row of its horizon (px of the whole rendered frame), the first row that is
// kept and how many rows there are. Where a point of the view falls in it (v < 0: above it, in the sky).
uniform vec4 uLandFrame;
vec2 landUv(vec2 vp) {
    float k = uLandFrame.x / uView.x;
    float x = vp.x * k;
    if (uCam.w > 0.5) x = uLandFrame.x - x;
    float y = uLandFrame.y + (vp.y - uCam.y) * k;
    return vec2(x / uLandFrame.x, (y - uLandFrame.z) / uLandFrame.w);
}

// Interleaved gradient noise: a different, well-spread value at every pixel.
float ign(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}
float hash13(vec3 p3) {
    p3 = fract(p3 * 0.1031);
    p3 += dot(p3, p3.zyx + 31.32);
    return fract((p3.x + p3.y) * p3.z);
}

// The filmic curve of the 0.9.6 sky (Atmosphere.tone): linear light in, display values out.
// The hour of colour: 1 while the Sun stands within a few degrees of the horizon, above it or below.
float hourOfColour() { return smoothstep(10.0, 2.5, uSunEl) * smoothstep(-8.0, -2.5, uSunEl); }
// How much of a beam a haze or a cloud sends on at an angle to it (mu: the cosine), for a forwardness g.
float hg(float mu, float g) { float g2 = g * g; return (1.0 - g2) / pow(1.0 + g2 - 2.0 * g * mu, 1.5); }
vec3 acesc(vec3 x) { return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }
float aces1(float x) { return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }
vec3 toneLinear(vec3 c) {
    c = max(c, 0.0);
    float l = luma(c);
    float s = l > 1e-6 ? aces1(l) / l : 0.0;
    // (0.14) The brighter a coloured light, the more of it is taken channel by channel, as film takes it: a strong
    // orange goes to yellow and then to white. Scaled as a whole (which keeps the hue), everything brighter than the
    // screen can show came out as one flat orange: the evening horizon was a stripe, and the Sun was lost in it.
    float hot = 0.3 + 0.55 * smoothstep(0.5, 2.5, l);
    vec3 o = min(c * s, 1.0) * (1.0 - hot) + acesc(c) * hot;
    float y = luma(o);
    return clamp(vec3(y) + (o - y) * 1.22, 0.0, 1.0);
}
vec3 srgb(vec3 x) { return mix(12.92 * x, 1.055 * pow(max(x, 1e-5), vec3(1.0 / 2.4)) - 0.055, step(0.0031308, x)); }
