// (0.27) The medium graphics' Ocean's waves: a port of PaintedSea.kt (the same shapes, colours and timing).
// Sea.draw(g, sea, w, hy, t, a, b, mix, overcast, dp): sea is meta.json's "sea"; a, b the two lights and mix of b.
(function (root) {
  const D = 11.7, EYE = 2.63, PERIOD = 7, LIFE = 4, BREAK = 7, RUNUP = 1.3;
  const smooth = (a, b, x) => { const k = Math.min(1, Math.max(0, (x - a) / (b - a))); return k * k * (3 - 2 * k); };
  const css = (a, c) => 'rgba(' + c.map(v => Math.round(Math.min(1, Math.max(0, v)) * 255)).join(',') + ',' + Math.min(1, Math.max(0, a)) + ')';
  function draw(g, sea, w, hy, t, a, b, mix, overcast, dp) {
    const hash = root.Clouds.hash;
    const ca = sea.colors[a], cb = sea.colors[b] || ca;
    if (!ca) return;
    const o = Math.min(1, Math.max(0, overcast || 0));
    const col = (k) => { const x = ca[k], y = cb[k]; return [0, 1, 2].map(i => x[i] + (y[i] - x[i]) * mix).map((v, i, arr) => {
      const l = 0.2126 * arr[0] + 0.7152 * arr[1] + 0.0722 * arr[2]; return (v + (l - v) * 0.5 * o) * (1 - 0.22 * o); }); };
    const foam = col('foam'), face = col('face'), shade = col('shade'), wet = col('wet');
    const xv = sea.vp * w;
    const q = (s) => sea.edge * D / (D + s);
    const Y = (s, x) => hy + q(s) * (xv - x);
    const sFar = D * (sea.edge / sea.far - 1);
    const step = Math.max(4 * dp, w / 90);
    const n0 = Math.floor(t / PERIOD);
    for (let n = n0 - LIFE + 1; n <= n0; n++) {
      const life = (t - n * PERIOD) / PERIOD;
      const h = (k, x) => hash(n, Math.floor(x / (37 * dp)) + 1000, k);
      // Smooth along the beach: between cells of 37 dp, eased (no steps).
      const nz = (k, x) => { const u = x / (37 * dp), i = Math.floor(u), f = u - i, e = f * f * (3 - 2 * f); return hash(n, i + 1000, k) * (1 - e) + hash(n, i + 1001, k) * e; };
      const wob = (x) => 0.6 + 0.4 * Math.sin(x / w * 7.1 + n * 1.7);
      if (life < LIFE - 1) {
        const s = sFar * (1 - life / (LIFE - 1));
        const near = 1 - s / sFar, fade = smooth(0, 0.12, near);
        const hm = s > BREAK ? 0.12 + 0.7 * smooth(sFar, BREAK, s) : 0.82 * smooth(0, BREAK, s);
        const broken = s < BREAK;
        const lift = (x) => (Y(s, x) - hy) * hm / EYE * wob(x);
        // The wave's body: the shade of its trough, and over it the turquoise face, lit through, up to the crest.
        const band2 = (k0, k1) => {
          g.beginPath();
          for (let x = -step; x <= w + step; x += step) { const y = Y(s, x) - lift(x) * k1; x < 0 ? g.moveTo(x, y) : g.lineTo(x, y); }
          for (let x = w + step; x >= -step; x -= step) { const yy = Y(s, x); g.lineTo(x, k0 < 0 ? yy + (yy - hy) * 0.012 : yy - lift(x) * k0); }
          g.closePath();
        };
        band2(-1, 0.45); g.fillStyle = css(fade * (broken ? 0.35 : 0.8), shade); g.fill();
        if (hm > 0.2) {
          band2(0.4, 1); g.fillStyle = css(fade * smooth(0.2, 0.4, hm) * (broken ? 0.55 : 0.92), face); g.fill();
          if (!broken) {
            g.beginPath();
            for (let x = 0; x <= w; x += 9 * dp) { const xx = x + 6 * dp * nz(4, x); const y = Y(s, xx); g.moveTo(xx, y - lift(xx) * 0.45); g.lineTo(xx, y - lift(xx) * (0.75 + 0.2 * nz(5, x))); }
            g.lineWidth = 1.1 * dp; g.strokeStyle = css(0.5 * fade * smooth(0.3, 0.55, hm), face.map((v, i) => v + (foam[i] - v) * 0.35)); g.stroke();
          }
        }
        // The crest's foam: flecks far out, a ragged band once it breaks.
        const cover = broken ? 1 : smooth(0.15, 0.45, hm);
        const band = (x) => Math.max(1.2 * dp * (0.4 + near), lift(x) * (broken ? 0.55 + 0.4 * smooth(BREAK, 0, s) : 0.35));
        g.beginPath();
        let run = [];
        const flush = () => {
          if (run.length > 1) {
            run.forEach(([x], i) => { const y = Y(s, x) - lift(x) - band(x) * (0.2 + 0.4 * nz(2, x)); i ? g.lineTo(x, y) : g.moveTo(x, y); });
            for (let i = run.length - 1; i >= 0; i--) { const x = run[i][0]; g.lineTo(x, Y(s, x) - lift(x) + 0.5 * band(x)); }
            g.closePath();
          }
          run = [];
        };
        for (let x = -step; x <= w + step; x += step) { if (h(1, x) < 0.25 + 0.75 * cover) run.push([x]); else flush(); }
        flush();
        g.fillStyle = css(fade * (broken ? 0.95 * (0.35 + 0.65 * smooth(0, BREAK * 0.6, s)) : 0.92), foam); g.fill();
        if (broken) {
          g.beginPath();
          for (let j = 0; j < 26; j++) {
            const back = s + 0.6 + 2.6 * hash(n, j, 6), xx = hash(n, j, 5) * (w + 60 * dp) - 30 * dp;
            const len = (6 + 22 * hash(n, j, 7)) * dp * (0.4 + near);
            g.moveTo(xx, Y(back, xx)); g.lineTo(xx + len, Y(back, xx + len));
          }
          g.lineWidth = 1.2 * dp; g.lineCap = 'round'; g.strokeStyle = css(0.7 * smooth(0, BREAK, s), foam); g.stroke();
        }
      } else {
        const p = life - (LIFE - 1);
        const up = p < 0.4 ? Math.sin(Math.PI / 2 * p / 0.4) : 1 - smooth(0.4, 1, p);
        const reach = -RUNUP * up;
        const front = [];
        for (let x = -step; x <= w + step; x += step) front.push([x, Y(reach * (0.7 + 0.6 * nz(3, x)), x)]);
        g.beginPath(); front.forEach(([x, y], i) => i ? g.lineTo(x, y) : g.moveTo(x, y));
        for (let x = w + step; x >= -step; x -= step) g.lineTo(x, Y(0.6, x));
        g.closePath(); g.fillStyle = css(0.45 * (1 - 0.6 * p), face); g.fill();
        g.beginPath(); front.forEach(([x, y], i) => i ? g.lineTo(x, y) : g.moveTo(x, y));
        g.lineWidth = (1.4 - 0.6 * p) * dp; g.lineJoin = 'round'; g.strokeStyle = css(0.9 * (1 - smooth(0.55, 1, p)), foam); g.stroke();
        if (p > 0.4) {
          g.beginPath();
          for (let x = -step, i = 0; x <= w + step; x += step, i++) { const y = Y(-RUNUP * (0.7 + 0.6 * nz(3, x)), x); i ? g.lineTo(x, y) : g.moveTo(x, y); }
          g.lineWidth = 0.9 * dp; g.strokeStyle = css(0.35 * (1 - smooth(0.4, 1, p)), foam.map((v, i) => v + (wet[i] - v) * 0.3)); g.stroke();
        }
      }
    }
  }
  root.Sea = { draw, PERIOD, LIFE };
})(typeof window !== 'undefined' ? window : globalThis);
