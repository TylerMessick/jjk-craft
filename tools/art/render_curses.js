// Headless turntable renders of GeckoLib curse models (geo + animation + texture + glowmask), faithful to GeckoLib's
// BakedModelFactory box UV and bone transforms (same maths as tools/preview/m2-ten-shadows.html).
// Needs node `gl`, `three@0.149`, `pngjs` (e.g. NODE_PATH=/tmp/gltest/node_modules) and an X display (xvfb-run).
//   node tools/art/render_curses.js <assets/jjkcraft> <outDir> '<json jobs>'
// jobs: [{"id":"fly_head","out":"fly_head_turn","anim":"idle","t":0.4,"yaws":[30,120,210,300],"night":false,"size":256}]
const fs = require('fs'), path = require('path');
const {PNG} = require('pngjs');
const T = require('three');
const [, , ASSETS, OUT, JOBS] = process.argv;
const jobs = JSON.parse(JOBS);
const S = 320;
const gl = require('gl')(S * 4, S, {preserveDrawingBuffer: true, antialias: false});
const canvas = {width: S * 4, height: S, style: {}, addEventListener() {}, removeEventListener() {}, getContext: () => gl};
const renderer = new T.WebGLRenderer({canvas, context: gl});
renderer.setSize(S * 4, S, false);

const tex = f => {
  const png = PNG.sync.read(fs.readFileSync(f));
  const t = new T.DataTexture(new Uint8Array(png.data), png.width, png.height, T.RGBAFormat);
  t.flipY = false; t.magFilter = T.NearestFilter; t.minFilter = T.NearestFilter; t.generateMipmaps = false; t.needsUpdate = true;
  return t;
};

function buildCube(c, TW, TH) {
  const inflate = (c.inflate || 0) / 16, size = c.size.map(v => v / 16);
  const o = [-(c.origin[0] + c.size[0]) / 16, c.origin[1] / 16, c.origin[2] / 16];
  const x0 = o[0] - inflate, y0 = o[1] - inflate, z0 = o[2] - inflate, x1 = o[0] + size[0] + inflate, y1 = o[1] + size[1] + inflate, z1 = o[2] + size[2] + inflate;
  const BLB = [x0, y0, z0], BRB = [x0, y0, z1], TLB = [x0, y1, z0], TRB = [x0, y1, z1], TLF = [x1, y1, z0], TRF = [x1, y1, z1], BLF = [x1, y0, z0], BRF = [x1, y0, z1];
  const Q = {W: [TRB, TLB, BLB, BRB], E: [TLF, TRF, BRF, BLF], N: [TLB, TLF, BLF, BLB], S: [TRF, TRB, BRB, BRF], U: [TRB, TRF, TLF, TLB], D: [BLB, BLF, BRF, BRB]};
  const mirror = c.mirror === true, [u, v] = c.uv, sx = Math.floor(c.size[0]), sy = Math.floor(c.size[1]), sz = Math.floor(c.size[2]);
  const uvd = {W: [[u + sz + sx, v + sz], [sz, sy]], E: [[u, v + sz], [sz, sy]], N: [[u + sz, v + sz], [sx, sy]], S: [[u + sz + sx + sz, v + sz], [sx, sy]], U: [[u + sz, v], [sx, sz]], D: [[u + sz + sx, v + sz], [sx, -sz]]};
  const pos = [], uv = [], idx = [];
  for (const dir of ['W', 'E', 'N', 'S', 'U', 'D']) {
    let verts = Q[dir]; if (dir === 'W' && mirror) verts = Q.E; if (dir === 'E' && mirror) verts = Q.W;
    const [[uu, vv], [us, vs]] = uvd[dir];
    let uW = (uu + us) / TW, vH = (vv + vs) / TH, u0 = uu / TW, v0 = vv / TH;
    if (!mirror) { const t = uW; uW = u0; u0 = t; }
    const uvs = [[u0, v0], [uW, v0], [uW, vH], [u0, vH]], b = pos.length / 3;
    verts.forEach((p, i) => { pos.push(...p); uv.push(...uvs[i]); });
    idx.push(b, b + 1, b + 2, b, b + 2, b + 3);
  }
  const g = new T.BufferGeometry();
  g.setAttribute('position', new T.Float32BufferAttribute(pos, 3)); g.setAttribute('uv', new T.Float32BufferAttribute(uv, 2));
  g.setIndex(idx); g.computeVertexNormals(); return g;
}
function sample(ch, t) {
  if (!ch) return null;
  if (Array.isArray(ch)) return ch;
  const keys = Object.keys(ch).map(Number).sort((a, b) => a - b);
  const val = k => { const e = ch[Object.keys(ch).find(s => Number(s) === k)]; return Array.isArray(e) ? e : (e.post || e.vector); };
  if (t <= keys[0]) return val(keys[0]);
  if (t >= keys[keys.length - 1]) return val(keys[keys.length - 1]);
  for (let i = 0; i < keys.length - 1; i++) if (t >= keys[i] && t <= keys[i + 1]) {
    const a = val(keys[i]), b = val(keys[i + 1]), f = (t - keys[i]) / (keys[i + 1] - keys[i]);
    return a.map((v, j) => v + (b[j] - v) * f);
  }
}
function instance(scene, id) {
  const dir = path.join(ASSETS);
  const geo = JSON.parse(fs.readFileSync(path.join(dir, 'geo/entity/curse', id + '.geo.json')))['minecraft:geometry'][0];
  const anims = JSON.parse(fs.readFileSync(path.join(dir, 'animations/entity/curse', id + '.animation.json'))).animations;
  const TW = geo.description.texture_width, TH = geo.description.texture_height;
  const mat = new T.MeshLambertMaterial({map: tex(path.join(dir, 'textures/entity/curse', id + '.png')), side: T.DoubleSide, alphaTest: 0.1});
  const gmat = new T.MeshBasicMaterial({map: tex(path.join(dir, 'textures/entity/curse', id + '_glowmask.png')), side: T.DoubleSide, transparent: true,
    blending: T.AdditiveBlending, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -1, polygonOffsetUnits: -1});
  const root = new T.Group(); scene.add(root);
  const bones = {}, order = [];
  for (const b of geo.bones) {
    const grp = new T.Group(); grp.matrixAutoUpdate = false;
    const bone = {def: b, grp, pivot: b.pivot || [0, 0, 0], rot0: b.rotation || [0, 0, 0]};
    bones[b.name] = bone; order.push(bone);
    for (const c of (b.cubes || [])) {
      const g = buildCube(c, TW, TH), holder = new T.Group(); holder.matrixAutoUpdate = false;
      if (c.rotation) {
        const p = [-(c.pivot[0]) / 16, c.pivot[1] / 16, c.pivot[2] / 16], r = [-(c.rotation[0]) * Math.PI / 180, -(c.rotation[1]) * Math.PI / 180, c.rotation[2] * Math.PI / 180];
        holder.matrix.copy(new T.Matrix4().makeTranslation(...p).multiply(new T.Matrix4().makeRotationZ(r[2])).multiply(new T.Matrix4().makeRotationY(r[1]))
          .multiply(new T.Matrix4().makeRotationX(r[0])).multiply(new T.Matrix4().makeTranslation(-p[0], -p[1], -p[2])));
      }
      holder.add(new T.Mesh(g, mat)); holder.add(new T.Mesh(g, gmat)); grp.add(holder);
    }
  }
  for (const b of order) (b.def.parent ? bones[b.def.parent].grp : root).add(b.grp);
  return {root, geo, pose(anim, t) {
    const an = anim ? anims[anim] : null;
    if (anim && !an) throw new Error(id + ': no animation ' + anim);
    if (an && an.loop === true) t = t % an.animation_length;
    for (const b of order) {
      const ab = an && an.bones[b.def.name] || {};
      const r = sample(ab.rotation, t) || [0, 0, 0], p = sample(ab.position, t) || [0, 0, 0], s = sample(ab.scale, t) || [1, 1, 1];
      const rx = -(b.rot0[0] + r[0]) * Math.PI / 180, ry = -(b.rot0[1] + r[1]) * Math.PI / 180, rz = (b.rot0[2] + r[2]) * Math.PI / 180;
      const pv = [-b.pivot[0] / 16, b.pivot[1] / 16, b.pivot[2] / 16];
      b.grp.matrix.copy(new T.Matrix4().makeTranslation(-p[0] / 16, p[1] / 16, p[2] / 16).multiply(new T.Matrix4().makeTranslation(...pv))
        .multiply(new T.Matrix4().makeRotationZ(rz)).multiply(new T.Matrix4().makeRotationY(ry)).multiply(new T.Matrix4().makeRotationX(rx))
        .multiply(new T.Matrix4().makeScale(s[0], s[1], s[2])).multiply(new T.Matrix4().makeTranslation(-pv[0], -pv[1], -pv[2])));
    }
  }};
}

for (const job of jobs) {
  const yaws = job.yaws || [35, 125, 215, 305];
  const n = yaws.length;
  renderer.setSize(S * n, S, false);
  const px = new Uint8Array(S * n * S * 4);
  const night = !!job.night;
  const scene = new T.Scene();
  scene.background = new T.Color(night ? 0x05060c : 0x8fa6c4);
  scene.add(new T.AmbientLight(0xffffff, night ? 0.06 : 0.55));
  const sun = new T.DirectionalLight(night ? 0x5566aa : 0xffffff, night ? 0.12 : 0.75); sun.position.set(0.4, 1, -0.6); scene.add(sun);
  const ground = new T.Mesh(new T.PlaneGeometry(8, 8), new T.MeshLambertMaterial({color: night ? 0x14181c : 0x5f7a45}));
  ground.rotation.x = -Math.PI / 2; scene.add(ground);
  const e = instance(scene, job.id);
  // frames: [[anim, t], ...] gives each tile its own pose (seen from yaws[i]); otherwise one pose for every tile
  const poses = job.frames || yaws.map(() => [job.anim || 'idle', job.t || 0]);
  let c, rad;
  const frame = () => {
    e.root.updateMatrixWorld(true);
    const box = new T.Box3().setFromObject(e.root);
    c = box.getCenter(new T.Vector3()); const sz = box.getSize(new T.Vector3());
    rad = Math.max(sz.x, sz.y, sz.z) * 0.62 + 0.15;
  };
  e.pose(poses[0][0], poses[0][1]); frame();
  const fixed = !job.frames && !job.refit;
  for (let i = 0; i < n; i++) {
    if (!fixed) { e.pose(poses[i][0], poses[i][1]); if (job.refit !== false) frame(); }
    // yaw: the angle the camera stands at around the model (0 = in front, the model faces -z)
    const a = yaws[i] * Math.PI / 180, dist = rad / Math.tan(T.MathUtils.degToRad(17));
    const cam = new T.PerspectiveCamera(34, 1, 0.05, 100);
    cam.position.set(c.x + Math.sin(a) * dist * 0.94, c.y + dist * 0.32, c.z - Math.cos(a) * dist * 0.94);
    cam.lookAt(c);
    renderer.setViewport(i * S, 0, S, S); renderer.setScissor(i * S, 0, S, S); renderer.setScissorTest(true);
    renderer.render(scene, cam);
  }
  gl.readPixels(0, 0, S * n, S, gl.RGBA, gl.UNSIGNED_BYTE, px);
  const png = new PNG({width: S * n, height: S});
  for (let y = 0; y < S; y++) png.data.set(px.subarray((S - 1 - y) * S * n * 4, (S - y) * S * n * 4), y * S * n * 4);
  fs.writeFileSync(path.join(OUT, (job.out || job.id) + '.png'), PNG.sync.write(png));
}
console.log('rendered', jobs.length);
