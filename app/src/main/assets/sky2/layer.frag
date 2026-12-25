// One layer of clouds in the light of the moment. A set of clouds was path traced under unit lights (tools/scenery/
// skybake.py); here its pictures are given the colours those lights have now: the Sun as reddened by the air below
// the layer, the glow of the twilight sky, the blue of the sky above, the light thrown up by the ground. The result
// (colour already multiplied by opacity, and opacity) is laid over the sky by scene.frag, slid by the wind.
// Drawn twice into one target while one set gives way to another (uLay.z: how much of this one).
uniform sampler2D tA;        // opacity
uniform sampler2D tF;        // how far (see skybake)
uniform sampler2D tK;        // lit by a white sky above
uniform sampler2D tG;        // lit by white ground below
uniform sampler2D tLit;      // lit by the Sun and by the glow of the moment (lit.frag)
uniform sampler2D tSky;      // the clear sky (for the colour far clouds fade into)
uniform sampler2D tNoise2D;  // the flat noise tile
uniform vec4 uLay;           // brightest light stored, the set's level (0 low, 1 middle, 2 high), share of this set, and
                             // 1 = the scene is mirrored (right to left), 2 = this set's picture is turned about (0.14: a
                             // set passes once as it was rendered and once the other way round), 3 = both
uniform vec4 uLayFrame;      // the set's own window of the sky: degrees to either side of its middle, its lowest and
                             // highest degrees over the horizon; how far right of its middle the view's middle stands now
out vec4 o;

// How much of the air's haze a sight line meets that climbs x scale heights on its way: all of it along the ground,
// little of it up to a high cloud.
float thinning(float x) { return x < 1e-3 ? 1.0 : (1.0 - exp(-x)) / x; }

void main() {
    vec2 uv = vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y) / uRes;
    // This pixel of the window, as a direction: degrees right of the view's middle and over the horizon. The set is a
    // wider window of its own, turned by its drift.
    float az = (uv.x - 0.5) * 2.0 * SKYWIN_AZ, el = SKYWIN_EL1 - uv.y * (SKYWIN_EL1 - SKYWIN_EL0);
    bool rtl = mod(uLay.w, 2.0) > 0.5, turned = uLay.w > 1.5;
    float saz = (rtl ? -az : az) + uLayFrame.w;
    vec2 tuv = vec2(0.5 + (turned ? -saz : saz) / (2.0 * uLayFrame.x), (uLayFrame.z - el) / (uLayFrame.z - uLayFrame.y));
    if (tuv.x <= 0.0 || tuv.x >= 1.0 || tuv.y <= 0.0 || tuv.y >= 1.0) { o = vec4(0.0); return; }
    // (Where this set has given way to its neighbour altogether, there is nothing to work out: see below.)
    float gone = smoothstep(0.5 * SKY_PITCH - 14.0, 0.5 * SKY_PITCH + 14.0, abs(saz) + sign(saz) * 0.2 * (el - 18.0));
    if (gone >= 1.0) { o = vec4(0.0); return; }
    // (0.13) Clouds are never still in themselves. A slow swirl carries every part of the picture a little this way
    // and that (a third of a degree at most), so that outlines swell and sink as a cloud's do; and their thin parts
    // form and melt away while their hearts stay: a slow pattern drifts through the set and feeds or starves what
    // is neither clear sky nor solid cloud.
    // (0.35) The noise tile has mipmaps, and these reads come after the returns above, where a GPU's own measure of
    // how fast a coordinate changes from pixel to pixel is undefined: the change per pixel is given instead (exact,
    // since the window is in equal angles: as the GPU measures it wherever the measure is defined).
    vec2 np = vec2(saz, el) * 0.033;
    vec2 ngx = vec2(0.033 * 2.0 * SKYWIN_AZ / uRes.x, 0.0), ngy = vec2(0.0, 0.033 * (SKYWIN_EL1 - SKYWIN_EL0) / uRes.y);
    vec2 swirl = (textureGrad(tNoise2D, np * 1.3 + vec2(uTime * 0.0040, uTime * 0.0027), ngx * 1.3, ngy * 1.3).rg - 0.5) * 1.5
               + (textureGrad(tNoise2D, np * 3.7 - vec2(uTime * 0.0090, uTime * 0.0060), ngx * 3.7, ngy * 3.7).rg - 0.5) * 0.20;
    tuv += swirl * vec2(turned ? -1.0 : 1.0, 1.0) / vec2(2.0 * uLayFrame.x, uLayFrame.z - uLayFrame.y);
    float a0 = texture(tA, tuv).r;
    if (a0 < 0.002) { o = vec4(0.0); return; }             // (open sky: most of most sets)
    float feed = textureGrad(tNoise2D, np + vec2(uTime * 0.0021, uTime * 0.0013), ngx, ngy).g * 0.62
               + textureGrad(tNoise2D, np * 2.9 - vec2(uTime * 0.0034, 0.0), ngx * 2.9, ngy * 2.9).b * 0.38;
    float a = clamp(a0 + (feed - 0.5) * 4.0 * a0 * (1.0 - a0), 0.0, 1.0);
    // The sets of a level pass side by side (SkyDirector.legs), SKY_PITCH degrees from one middle to the next, each
    // 94 degrees wide: over the 28 degrees they share, the one breaks up and thins out as the other gathers. Not along
    // a line (the edge of an overcast would cross the sky as a wall): in patches, as a sheet of cloud really ends,
    // the gaps growing until nothing is left.
    // (The line the patches thin out along leans, the same way at both ends of a set, so that neighbours fit.)
    if (gone > 0.0) {
        // (Large lobes, patches and a ragged fringe: three sizes of the same grain.)
        vec2 bp = vec2(saz * 0.021, el * 0.050 + 0.37 * uLay.y);
        vec2 bgx = vec2(0.021 * 2.0 * SKYWIN_AZ / uRes.x, 0.0), bgy = vec2(0.0, 0.050 * (SKYWIN_EL1 - SKYWIN_EL0) / uRes.y);
        float lobes = (textureGrad(tNoise2D, bp * 0.31 + 0.17, bgx * 0.31, bgy * 0.31).r - 0.5) * 3.2;
        float cells = textureGrad(tNoise2D, bp * 0.9, bgx * 0.9, bgy * 0.9).b * 0.7 + textureGrad(tNoise2D, bp * 2.7 + 0.4, bgx * 2.7, bgy * 2.7).b * 0.3;
        // (0.37: the patches weigh more than the large lobes: with the lobes ruling, a set ended along one ragged line,
        // and an overcast giving way stood at the screen's edge as a tall grey wall: the coordinator on the midday
        // sheets. Finer patches than these cut a sheet into specks.)
        float patches = clamp(0.5 + lobes * 0.20 + (cells - 0.45) * 3.6, 0.0, 1.0);
        a *= smoothstep(-0.20, 0.16, patches - 1.4 * gone + 0.16);
        // (0.37) And what is left of it thins all the way as it goes, as a sheet does towards its end: not solid to its
        // last patch.
        a *= mix(1.0, 0.25, smoothstep(0.0, 0.70, gone));
    }
    if (a < 0.002) { o = vec4(0.0); return; }
    vec2 lit = texture(tLit, vec2(rtl ? 1.0 - tuv.x : tuv.x, 1.0 - tuv.y)).rg;
    float sun = sq(lit.r) * uLay.x, glow = sq(lit.g) * uLay.x;
    float fromSky = sq(texture(tK, tuv).r) * uLay.x, fromGround = sq(texture(tG, tuv).r) * uLay.x;
    // (0.37, the coordinator on the midday sheets: "every cumulus has a bright white outline, like a cut-out".) In the
    // pictures the lowest few texels of a heaped cloud's base hold three times the light of the Suns beside it, and a
    // third more of the ground's, than its body does: by day that came out as a bright band all along every flat dark
    // base. A high Sun does not reach under a cloud; the ground's light there is held to the body's. (Where more of the
    // cloud lies above than below: its underside. An evening's low Sun keeps its burning undersides.)
    if (uLay.y < 0.5 && uSunEl > 8.0) {
        float dv = 11.0 / float(textureSize(tA, 0).y);
        float under = smoothstep(0.20, 0.95, texture(tA, tuv - vec2(0.0, dv)).r - texture(tA, tuv + vec2(0.0, dv)).r)
                    * smoothstep(8.0, 18.0, uSunEl);
        sun *= 1.0 - 0.50 * under;
        fromGround *= 1.0 - 0.30 * under;
    }

    float moonW = smoothstep(-6.0, -10.0, uSunEl);
    // (0.14) The Sun's light on this cloud, where this cloud is. The view looks towards where the Sun rises and
    // sets, so a far cloud stands nearer the Sun's side of the Earth than we do: there the Sun is higher by a degree
    // for every 111 km, and the cloud is high besides. That is the whole of an evening sky: when the Sun has set for
    // us, the far clouds are still gold, nearer ones are orange and then red, the nearest have gone grey, and the
    // high clouds burn longest. (Until 0.13 every cloud of a level had one light: all lit, then all grey.)
    float far = texture(tF, tuv).r;
    float km = -30.0 * log(max(1.0 - far, 1e-3));
    float azs = (uCam.w > 0.5 ? -az : az) * DEG;                    // (the scene's own x runs the other way when mirrored)
    float sunAz = atan(uSunDir.x, uSunDir.z);
    float elThere = uSunEl + km * cos(azs - sunAz) / 111.2;
    // (A low cloud is lit at the height it really stands, from how far it is and how high it is seen, the Earth
    // curving away under it: the head of a thunderstorm stands ten kilometres and more up and keeps the Sun long
    // after its base and the low clouds round it have lost it, pink and gold over a grey sky. The middle and high
    // clouds are thin layers at their own heights: worked out from their distance pictures, which are rough for
    // thin cloud, their evening light came out grainy.)
    float high = uLay.y < 0.5 ? clamp(max(1.2, km * max(sin(el * DEG), 0.0) + km * km / 12742.0), 0.2, 14.0)
               : uLay.y < 1.5 ? 5.5 : 9.5;
    // (0.37) The Earth's shadow as the cloud sees it. From height h the horizon dips sqrt(2h/R); the grazing light is
    // bent round the Earth by the air besides, so a cloud keeps the Sun until it stands some 1.75 times that under the
    // cloud's horizon: 1.8 degrees at 1 km, 2.5 at 2 km, 4 at 5 km. The table below (trans.frag) knows only the
    // straight line: the Sun's depth is read there shrunk by the same 1.75, so its colours reach the shadow's edge.
    float dip = sqrt(2.0 * high / RE) / DEG, shadowEl = -1.75 * dip;
    float elGeo = elThere >= 0.0 ? elThere : elThere / 1.75;
    // (25 December 2026) The Sun's light has gone from every cloud by six degrees under the horizon: there the pictures
    // change from the Sun's to the Moon's (RealSkyFrame.of), and what was left of it changed with them in one frame.
    vec3 direct = warm(transmittance(high, sin(elGeo * DEG)) * mSunWhite()) * smoothstep(-6.0, -5.0, uSunEl) + mMoonLight() * moonW;
    // (0.37, the afterglow) Along the grazing path the table's light dies long before the cloud's shadow comes, so in
    // the first quarter hour after sunset every low cloud went grey at once. A real one does not: lit from below by the
    // Sun still shining at its height, it burns orange, then red, then pink and magenta, and goes grey-violet as the
    // shadow reaches it; the low clouds first, the high ones last, the side towards the Sun the longest. The light it
    // has is the Sun's at its own horizon, coloured by how far under that horizon the Sun now is.
    float below = clamp(elThere / shadowEl, 0.0, 1.0);
    // (25 December 2026) The shadow takes a sheet of middle or high cloud over a quarter of an hour, not in two or three
    // minutes: its near and far ends, and its thickness, stand in the shadow at different times.
    float sees = uLay.y < 0.5 ? (1.0 - smoothstep(0.85, 1.10, elThere / shadowEl)) * smoothstep(-6.0, -5.0, uSunEl)
               : (1.0 - smoothstep(0.55, 1.50, elThere / shadowEl)) * smoothstep(-6.0, -2.8, uSunEl);
    vec3 ramp = below < 0.60 ? mix(vec3(1.00, 0.60, 0.26), vec3(1.00, 0.42, 0.18), below / 0.60)
              : below < 0.90 ? mix(vec3(1.00, 0.42, 0.18), vec3(1.00, 0.28, 0.22), (below - 0.60) / 0.30)
              : below < 0.97 ? mix(vec3(1.00, 0.28, 0.22), vec3(0.95, 0.38, 0.56), (below - 0.90) / 0.07)
              : mix(vec3(0.95, 0.38, 0.56), vec3(0.60, 0.46, 0.72), (below - 0.97) / 0.03);
    float azs0 = (uCam.w > 0.5 ? -az : az) * DEG;
    float towards = smoothstep(-0.3, 0.9, cos(azs0 - atan(uSunDir.x, uSunDir.z)));
    vec3 edge = luma(warm(transmittance(high, sin(0.3 * DEG)) * mSunWhite())) * ramp * mix(1.0, 0.35, below) * sees * (0.55 + 0.45 * towards);
    float afterW = smoothstep(0.6, -0.4, elThere) * (1.0 - moonW);
    direct = mix(direct, max(direct, edge), afterW);
    vec3 ambTop = mAmbTop(), ambLow = mAmbLow();
    vec3 dome = mix(ambLow, ambTop, 0.6);
    // (0.14) In the evening a cloud's shaded side is lit by the whole blue dome, not by the narrow orange band at
    // the Sun's horizon: it is slate and blue-grey, and the Sun's colours burn against that. (Warm light and warm
    // shade together made every evening cloud khaki.)
    dome = mix(dome, luma(dome) * vec3(0.78, 0.95, 1.38), 0.65 * smoothstep(7.0, -2.0, uSunEl));
    // (16 December 2026, the coordinator: the towers' shade blue-grey where photographs of Gulf cumulus show it a
    // neutral grey; measured, mid tones +47 blue over red, shade +55, against +9 and -8 in the UAE photograph.) By day a
    // heaped cloud's shade is lit mostly by its own sunlit body and by the sand under it, not by the blue dome: the
    // skylight it takes is greyed, and sunlit sand sends up a warm light. (The evening keeps its slate shade, above.)
    float day = uLay.y < 0.5 ? smoothstep(6.0, 16.0, uSunEl) * (1.0 - moonW) : 0.0;
    dome = mix(dome, luma(dome) * vec3(1.02, 1.0, 0.96), 0.85 * day);
    // The ground under the clouds: a third of the light that falls on it comes back up.
    vec3 ground = mix(0.30, 0.38, day) * (mSunGround() * max(uSunTrue.y, 0.0) * mix(vec3(1.0), vec3(1.10, 1.0, 0.84), day) + dome);
    // (And their sunlit heads a little warm, as in the photographs: white with a breath of the afternoon's gold.)
    // (Measured against the UAE and Riyadh photographs, their middle tones some 175 where ours were 150: a heaped cloud
    // by day is the brightest thing in its picture, a tenth brighter than the other clouds are exposed.)
    direct *= mix(vec3(1.0), vec3(1.03, 1.0, 0.95) * 1.25, day);
    dome *= 1.0 + 0.40 * day;
    // (22 December 2026, the coordinator: in the late afternoon the tall clouds looked flat and pale, and the heaped
    // ones a little warm: blue under red by 14 where the photographs have it 9 over.) With the Sun between some 4 and
    // 20 degrees up a heaped cloud's shade is lit by the sky, a neutral, faintly blue grey, and stands darker against
    // its sunlit head, which is white with only a breath of the low Sun's gold: that is its form.
    float late = uLay.y < 0.5 ? smoothstep(3.0, 7.0, uSunEl) * smoothstep(24.0, 14.0, uSunEl) * (1.0 - moonW) : 0.0;
    dome = mix(dome, luma(dome) * vec3(0.90, 1.0, 1.16), 0.9 * late) * (1.0 - 0.40 * late);
    ground = mix(ground, luma(ground) * vec3(0.95, 1.0, 1.06), 0.8 * late) * (1.0 - 0.40 * late);
    direct = mix(direct, luma(direct) * vec3(1.01, 1.0, 0.99), 0.7 * late) * (1.0 + 0.20 * late);
    // (Clouds are exposed a little up, as the land is held a little down: in a photograph they are the brightest things.)
    vec3 c = (sun * direct + glow * mGlow() * mix(1.0, 0.55, smoothstep(2.0, -3.0, uSunEl))) * 1.15 + fromSky * dome * 0.9 + fromGround * ground * 0.8;
    // (0.14) What makes an evening sky, and what the pictures alone do not hold (rendered under a low Sun a cloud
    // seen from the Sun's far side is nearly black: until 0.13 the evening's clouds were grey with pale rims).
    // Light comes through a cloud where it is thin, and most of it goes on nearly the way it came: thin cloud near
    // the Sun blazes, and every cloud on that side of the sky is rimmed and veined with the Sun's colour. (How thin
    // a cloud is, the picture lit by the sky above knows: where light from above comes through to us below.)
    vec3 vdir = vec3(cos(el * DEG) * sin(azs), sin(el * DEG), cos(el * DEG) * cos(azs));
    float mu = dot(vdir, uSunDir);
    float lowSun = smoothstep(26.0, 6.0, uSunEl);
    float through = 0.7 * hg(mu, 0.80) + 0.3 * hg(mu, 0.45);
    // (Heaped clouds are thick: little comes through them, and that at their edges.)
    float thinKind = uLay.y < 0.5 ? 0.45 : 1.0;
    c += direct * fromSky * through * 0.15 * thinKind * mix(0.06, 1.0, lowSun);
    // And once the Sun stands lower than the cloud itself, its light runs along the cloud's underside and catches
    // every fold of it from below: the undersides burn. (The picture lit by the ground knows what is seen from
    // below.)
    // (Which folds catch it, the picture rendered under the low Sun knows, though it holds them dark: a grazing light
    // gives little to a level underside. Its relief is kept and its strength raised, so a sheet of cloud is not
    // painted one flat colour.)
    c += direct * (0.09 * fromGround + 2.6 * sun) * thinKind * smoothstep(3.5, -0.5, elThere);
    // (0.37) In the afterglow the light comes from under the cloud's horizon: it falls on what the picture lit from
    // below shows, the undersides and the sides towards the Sun, heaped cloud and sheet alike.
    c += edge * fromGround * 0.9 * afterW;
    // (16 December 2026, the coordinator: "a crisper bright rim when backlit", as on the Dammam photograph.) A heaped
    // cloud near the Sun is dark in its body and edged with a thin bright line where its edge is thin: the light that
    // goes on through it, nearly the way it came. Only on the side of its outline that faces the Sun (where the
    // picture, a quarter of a degree towards the Sun, is clearer than here): lit all round, the outline read as a
    // cut-out's white edge, which the coordinator rejected in 0.37.
    if (day > 0.0 && mu > 0.85) {
        vec2 toSun = vec2((uCam.w > 0.5 ? -1.0 : 1.0) * sunAz / DEG - az, uSunEl - el);
        toSun = toSun / max(length(toSun), 1e-3) * 0.25;
        vec2 step = vec2(toSun.x * (rtl ? -1.0 : 1.0) * (turned ? -1.0 : 1.0) / (2.0 * uLayFrame.x), -toSun.y / (uLayFrame.z - uLayFrame.y));
        float facing = smoothstep(0.05, 0.45, a0 - texture(tA, tuv + step).r);
        c += direct * facing * day * smoothstep(0.85, 0.985, mu) * 1.2;
    }

    // Far clouds fade into the air in front of them, which has the colour of the sky behind them. The haze lies low:
    // the foot of a far tower dissolves in it while its head, seen through thin air high up, stays crisp and white.
    float te = tan(el * DEG), ta = tan(az * DEG);
    float vx = 1.15 * ta;                                                     // across the view, 0 = its middle
    float row = min(uCam.y - te * sqrt(1.0 + ta * ta) * 1.15 * uView.x, uCam.y - 0.012 * uView.y);
    vec3 haze = texture(tSky, vec2(clamp(0.5 + vx, 0.02, 0.98), 1.0 - row / uView.y)).rgb;
    float up = km * max(te, 0.0) / sqrt(1.0 + te * te);
    // (16 December 2026) By day the air between us and a heaped cloud over the desert is dusty: its light is a pale
    // grey-white, not the blue of the clean sky behind the cloud, and the far towers fade to that (the photographs).
    haze = mix(haze, vec3(luma(haze)) * vec3(1.0, 0.99, 0.96), 0.6 * day);
    float fog = 1.0 - exp(-(0.55 * uHaze + 0.25) * km / 30.0 * (0.25 * thinning(up / 8.0) + 0.75 * thinning(up / 1.6)));
    // (0.14: the middle and high clouds keep more of their own light to the horizon. Faded all the way into the sky
    // behind them, a veil of high cloud stopped short of the evening's horizon, and the bare sky under it showed as a
    // band with an edge.)
    c = mix(c * a / max(texture(tA, tuv).r, 1e-3), haze * a, fog * (uLay.y < 0.5 ? 0.92 : uLay.y < 1.5 ? 0.80 : 0.68) * (1.0 - 0.5 * late));
    o = vec4(c, a) * uLay.z;
}
