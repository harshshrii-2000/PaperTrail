/* PaperTrail 3D — scroll-driven document journey (Three.js) */
import * as THREE from "three";

(function () {
  const canvas = document.getElementById("pipeCanvas");
  const wrap = document.querySelector(".pipe-wrap");
  if (!canvas || !wrap) return;
  const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  try { init(); } catch (err) { canvas.style.display = "none"; showAllStages(); }

  function showAllStages() {
    document.querySelectorAll(".stage").forEach((s) => s.classList.add("on"));
  }

  function init() {
    const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.75));
    renderer.outputColorSpace = THREE.SRGBColorSpace;

    const scene = new THREE.Scene();
    scene.fog = new THREE.Fog(0xede4cf, 9, 30);

    const camera = new THREE.PerspectiveCamera(46, 1, 0.1, 120);
    camera.position.set(0, 1.5, 8);

    scene.add(new THREE.HemisphereLight(0xfff7e8, 0xc9b98f, 1.1));
    const key = new THREE.DirectionalLight(0xfff1dc, 1.4);
    key.position.set(5, 8, 6);
    scene.add(key);

    /* ground */
    const ground = new THREE.Mesh(
      new THREE.PlaneGeometry(80, 90),
      new THREE.MeshStandardMaterial({ color: 0xe4d7b8, roughness: 1 })
    );
    ground.rotation.x = -Math.PI / 2;
    ground.position.y = -2.4;
    scene.add(ground);

    /* --- texture helpers --- */
    function docTexture(accent, lines) {
      const c = document.createElement("canvas");
      c.width = 256; c.height = 340;
      const g = c.getContext("2d");
      g.fillStyle = "#FBF8F0"; g.fillRect(0, 0, 256, 340);
      g.strokeStyle = "rgba(29,23,18,.2)"; g.lineWidth = 6; g.strokeRect(3, 3, 250, 334);
      if (accent) { g.fillStyle = accent; g.fillRect(3, 3, 250, 52); }
      g.fillStyle = "#DCD2B8";
      const n = lines || 10;
      for (let i = 0; i < n; i++) {
        const y = (accent ? 92 : 40) + i * 24, w = 208 - ((i * 53) % 80);
        if (y > 310) break;
        g.fillRect(24, y, w, 7);
      }
      const t = new THREE.CanvasTexture(c);
      t.colorSpace = THREE.SRGBColorSpace;
      return t;
    }
    const TEX = {
      rust: docTexture("#B0511F"), forest: docTexture("#2F5240"),
      brass: docTexture("#97742A"), ink: docTexture("#1D1712"),
      plain: docTexture(null, 12),
    };
    const sheetGeo = new THREE.PlaneGeometry(1.35, 1.8);
    const sheet = (tex) => new THREE.Mesh(sheetGeo,
      new THREE.MeshStandardMaterial({ map: tex, roughness: 0.9, side: THREE.DoubleSide }));

    const animated = []; // fn(t, dt) hooks

    /* === STATION 1 · UPLOAD (z = 2) === */
    const s1 = new THREE.Group(); s1.position.z = 2; scene.add(s1);
    const manila = new THREE.MeshStandardMaterial({ color: 0xd9c69a, roughness: 0.9 });
    const back = new THREE.Mesh(new THREE.BoxGeometry(2.6, 1.9, 0.1), manila);
    back.position.set(0, -0.6, -0.25); s1.add(back);
    const tab = new THREE.Mesh(new THREE.BoxGeometry(0.9, 0.34, 0.1),
      new THREE.MeshStandardMaterial({ color: 0xb0511f, roughness: 0.8 }));
    tab.position.set(-0.7, 0.5, -0.25); s1.add(tab);
    const front = new THREE.Mesh(new THREE.BoxGeometry(2.6, 1.25, 0.1), manila);
    front.position.set(0, -0.95, 0.25); s1.add(front);
    const flyers = [];
    for (let i = 0; i < 3; i++) {
      const f = sheet([TEX.rust, TEX.forest, TEX.brass][i]);
      s1.add(f); flyers.push(f);
    }
    animated.push((t) => {
      flyers.forEach((f, i) => {
        const k = (t * 0.35 + i / 3) % 1;
        const a = Math.PI * (0.15 + k * 0.75);
        f.position.set(Math.cos(a) * 3.1, Math.sin(a) * 2.6 - 0.4, 0.6 - k * 0.6);
        f.rotation.set(-0.3, Math.sin(a) * 0.6, 0.25);
        f.material.opacity = 1; f.material.transparent = k > 0.86;
        if (k > 0.86) f.material.opacity = 1 - (k - 0.86) / 0.14;
      });
    });
    s1.scale.setScalar(0.85); s1.position.y = -0.25;

    /* === STATION 2 · HASH (z = -12) === */
    const s2 = new THREE.Group(); s2.position.z = -12; scene.add(s2);
    const cube = new THREE.Mesh(new THREE.BoxGeometry(1.7, 1.7, 1.7),
      new THREE.MeshStandardMaterial({ color: 0x1d1712, roughness: 0.45, metalness: 0.25 }));
    s2.add(cube);
    const edges = new THREE.LineSegments(
      new THREE.EdgesGeometry(cube.geometry),
      new THREE.LineBasicMaterial({ color: 0xb0511f })
    );
    s2.add(edges);
    const halo = new THREE.Mesh(new THREE.BoxGeometry(2.05, 2.05, 2.05),
      new THREE.MeshBasicMaterial({ color: 0xb0511f, transparent: true, opacity: 0.1, side: THREE.BackSide }));
    s2.add(halo);
    animated.push((t) => { s2.rotation.y = t * 0.5; s2.rotation.x = Math.sin(t * 0.4) * 0.18; s2.position.y = Math.sin(t * 0.8) * 0.18; });

    /* === STATION 3 · VERSIONS (z = -26) === */
    const s3 = new THREE.Group(); s3.position.z = -26; scene.add(s3);
    const stack = [];
    const vtex = [TEX.rust, TEX.forest, TEX.brass, TEX.ink, TEX.rust];
    for (let i = 0; i < 5; i++) {
      const sh = sheet(vtex[i]);
      sh.position.set(i * 0.16, -0.9 + i * 0.2, -i * 0.09);
      sh.rotation.y = -0.12 * i;
      s3.add(sh); stack.push(sh);
    }
    const top = stack[4], topBaseY = top.position.y;
    animated.push((t) => {
      const k = Math.max(0, Math.sin(t * 1.1));
      top.position.y = topBaseY + k * 1.1;
      top.rotation.z = k * 0.22;
      top.rotation.y = -0.48 + k * 0.3;
    });

    /* === STATION 4 · AUDIT (z = -40) === */
    const s4 = new THREE.Group(); s4.position.z = -40; scene.add(s4);
    const bookMat = new THREE.MeshStandardMaterial({ map: TEX.plain, roughness: 0.9, side: THREE.DoubleSide });
    const pg = new THREE.PlaneGeometry(1.5, 2.0);
    const left = new THREE.Mesh(pg, bookMat);
    left.position.set(-0.68, -0.4, 0); left.rotation.y = 0.5;
    const right = new THREE.Mesh(pg, bookMat);
    right.position.set(0.68, -0.4, 0); right.rotation.y = -0.5;
    s4.add(left, right);
    const beam = new THREE.Mesh(
      new THREE.CylinderGeometry(0.45, 0.85, 4.5, 24, 1, true),
      new THREE.MeshBasicMaterial({ color: 0x97742a, transparent: true, opacity: 0.1, side: THREE.DoubleSide, blending: THREE.AdditiveBlending, depthWrite: false })
    );
    beam.position.y = 1.6; s4.add(beam);
    const R = 70, rp = new Float32Array(R * 3);
    for (let i = 0; i < R; i++) {
      rp[i * 3] = (Math.random() - 0.5) * 1.6;
      rp[i * 3 + 1] = Math.random() * 4.5;
      rp[i * 3 + 2] = (Math.random() - 0.5) * 1.6;
    }
    const rgeo = new THREE.BufferGeometry();
    rgeo.setAttribute("position", new THREE.BufferAttribute(rp, 3));
    const rise = new THREE.Points(rgeo, new THREE.PointsMaterial({
      color: 0x97742a, size: 0.06, transparent: true, opacity: 0.8, depthWrite: false,
    }));
    s4.add(rise);
    animated.push((t, dt) => {
      const pa = rgeo.attributes.position;
      for (let i = 0; i < R; i++) {
        let y = pa.getY(i) + dt * 0.7;
        if (y > 4.5) y = 0;
        pa.setY(i, y);
      }
      pa.needsUpdate = true;
      beam.rotation.y = t * 0.3;
    });

    /* --- scroll progress --- */
    let targetP = 0, p = 0;
    const stages = Array.from(document.querySelectorAll(".stage"));
    const dots = Array.from(document.querySelectorAll(".pipe-progress .dot"));
    function measure() {
      const r = wrap.getBoundingClientRect();
      const total = wrap.offsetHeight - window.innerHeight;
      targetP = Math.min(1, Math.max(0, -r.top / total));
    }
    function applyStage() {
      const idx = Math.min(3, Math.floor(p * 4));
      stages.forEach((s, i) => s.classList.toggle("on", i === idx));
      dots.forEach((d, i) => d.classList.toggle("on", i === idx));
    }
    window.addEventListener("scroll", measure, { passive: true });
    window.addEventListener("resize", () => { measure(); resize(); });
    measure();

    function resize() {
      const w = canvas.clientWidth || canvas.parentElement.clientWidth;
      const h = canvas.clientHeight || canvas.parentElement.clientHeight;
      renderer.setSize(w, h, false);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
    }
    resize();

    let visible = true;
    new IntersectionObserver((es) => { visible = es[0].isIntersecting; })
      .observe(document.getElementById("pipeline"));

    const clock = new THREE.Clock();
    const STZ = [2, -12, -26, -40];   // station z positions
    const STAND = 7.5;                // camera standoff distance per station
    function frame() {
      requestAnimationFrame(frame);
      if (!visible) return; // note: no document.hidden check — headless/prerender still paints
      const dt = Math.min(clock.getDelta(), 0.05);
      const t = clock.elapsedTime;

      p += (targetP - p) * 0.1;
      if (Math.abs(targetP - p) < 0.0005) p = targetP;
      applyStage();

      // eased station-to-station dolly: dwell at each station, never clip through it
      const f = Math.min(2.9999, Math.max(0, p) * 3);
      const i = Math.floor(f);
      let fr = f - i;
      fr = fr * fr * (3 - 2 * fr); // smoothstep dwell
      const zA = STZ[i] + STAND, zB = STZ[Math.min(3, i + 1)] + STAND;
      const camZT = zA + (zB - zA) * fr;
      camera.position.z += (camZT - camera.position.z) * 0.09;
      const arcX = Math.sin(fr * Math.PI) * 3.0; // swing around the station mid-flight
      const swayX = Math.sin(p * Math.PI * 2) * 1.2;
      camera.position.x += ((swayX + arcX) - camera.position.x) * 0.08;
      camera.position.y += (1.6 + Math.sin(p * Math.PI) * 0.35 - camera.position.y) * 0.08;
      camera.lookAt(camera.position.x * 0.35, 0.55, camZT - STAND);

      for (const fn of animated) fn(t, dt);
      renderer.render(scene, camera);
    }

    if (reduced) {
      p = targetP = 0.3; applyStage();
      for (const fn of animated) fn(2, 0.016);
      camera.position.set(0, 1.6, STZ[0] + STAND);
      camera.lookAt(0, 0.55, STZ[0]);
      renderer.render(scene, camera);
    }
    else frame();
  }
})();
