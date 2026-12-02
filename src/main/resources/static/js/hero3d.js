/* PaperTrail 3D — hero scene: a rising stream of paper documents (Three.js) */
import * as THREE from "three";

(function () {
  const canvas = document.getElementById("heroCanvas");
  if (!canvas) return;
  const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  try { init(); } catch (err) { canvas.style.display = "none"; }

  function init() {
    const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.75));
    renderer.outputColorSpace = THREE.SRGBColorSpace;

    const scene = new THREE.Scene();
    scene.fog = new THREE.Fog(0xf5f0e6, 11, 26);

    const camera = new THREE.PerspectiveCamera(42, 1, 0.1, 100);
    camera.position.set(0, 0.4, 10);

    /* lights — warm, zero blue */
    scene.add(new THREE.HemisphereLight(0xfff7e8, 0xcbb98f, 1.05));
    const key = new THREE.DirectionalLight(0xfff1dc, 1.35);
    key.position.set(5, 7, 6);
    scene.add(key);
    const rim = new THREE.DirectionalLight(0xe8d9b8, 0.5);
    rim.position.set(-6, -2, 4);
    scene.add(rim);

    /* document texture: paper sheet with accent header + text lines */
    function docTexture(accent) {
      const c = document.createElement("canvas");
      c.width = 256; c.height = 340;
      const g = c.getContext("2d");
      g.fillStyle = "#FBF8F0"; g.fillRect(0, 0, 256, 340);
      g.strokeStyle = "rgba(29,23,18,.18)"; g.lineWidth = 6; g.strokeRect(3, 3, 250, 334);
      g.fillStyle = accent; g.fillRect(3, 3, 250, 52);
      g.fillStyle = "rgba(255,255,255,.9)"; g.fillRect(24, 20, 110, 10);
      g.fillStyle = "rgba(255,255,255,.45)"; g.fillRect(24, 36, 70, 6);
      g.fillStyle = "#DCD2B8";
      for (let i = 0; i < 9; i++) {
        const y = 92 + i * 24, w = 208 - ((i * 53) % 80);
        g.fillRect(24, y, w, 7);
      }
      g.fillStyle = "#B9AE97"; g.font = "11px monospace";
      g.fillText("SHA-256  ·  v" + (1 + (Math.random() * 3 | 0)), 24, 322);
      const t = new THREE.CanvasTexture(c);
      t.colorSpace = THREE.SRGBColorSpace;
      t.anisotropy = 4;
      return t;
    }
    const ACCENTS = ["#B0511F", "#2F5240", "#97742A", "#1D1712"];
    const textures = ACCENTS.map(docTexture);

    /* the rising paper stream */
    const sheets = [];
    const geo = new THREE.PlaneGeometry(1.12, 1.52);
    const N = 26;
    for (let i = 0; i < N; i++) {
      const mat = new THREE.MeshStandardMaterial({
        map: textures[i % textures.length], roughness: 0.9, metalness: 0,
        side: THREE.DoubleSide,
      });
      const m = new THREE.Mesh(geo, mat);
      const s = {
        mesh: m,
        t: Math.random(),
        speed: 0.045 + Math.random() * 0.05,
        phase: Math.random() * Math.PI * 2,
        sway: 2.4 + Math.random() * 1.6,
        tilt: (Math.random() - 0.5) * 0.9,
      };
      sheets.push(s);
      scene.add(m);
    }

    /* centrepiece: the master document + brass orbit ring */
    const heroDoc = new THREE.Mesh(
      new THREE.PlaneGeometry(1.6, 2.12),
      new THREE.MeshStandardMaterial({ map: textures[0], roughness: 0.85, side: THREE.DoubleSide })
    );
    heroDoc.position.set(2.9, 0.15, 0.2);
    scene.add(heroDoc);
    const ring = new THREE.Mesh(
      new THREE.TorusGeometry(1.55, 0.024, 12, 90),
      new THREE.MeshStandardMaterial({ color: 0x97742a, roughness: 0.35, metalness: 0.65 })
    );
    ring.position.copy(heroDoc.position);
    ring.rotation.x = Math.PI / 2.25;
    scene.add(ring);
    const ring2 = ring.clone();
    ring2.geometry = new THREE.TorusGeometry(1.85, 0.015, 12, 90);
    ring2.material = new THREE.MeshStandardMaterial({ color: 0xb0511f, roughness: 0.4, metalness: 0.5 });
    ring2.rotation.x = Math.PI / 1.8;
    scene.add(ring2);

    /* warm dust motes */
    const P = 220, pos = new Float32Array(P * 3), seed = new Float32Array(P);
    for (let i = 0; i < P; i++) {
      pos[i * 3] = (Math.random() - 0.5) * 17;
      pos[i * 3 + 1] = (Math.random() - 0.5) * 11;
      pos[i * 3 + 2] = (Math.random() - 0.5) * 9;
      seed[i] = Math.random() * Math.PI * 2;
    }
    const pgeo = new THREE.BufferGeometry();
    pgeo.setAttribute("position", new THREE.BufferAttribute(pos, 3));
    const dust = new THREE.Points(pgeo, new THREE.PointsMaterial({
      color: 0xc7a86b, size: 0.045, transparent: true, opacity: 0.55, depthWrite: false,
    }));
    scene.add(dust);

    /* mouse parallax */
    let mx = 0, my = 0, tx = 0, ty = 0;
    window.addEventListener("pointermove", (e) => {
      mx = (e.clientX / window.innerWidth - 0.5) * 2;
      my = (e.clientY / window.innerHeight - 0.5) * 2;
    }, { passive: true });

    /* sizing — pull the camera back on narrow/portrait screens */
    let baseZ = 10;
    function resize() {
      const w = canvas.clientWidth || canvas.parentElement.clientWidth;
      const h = canvas.clientHeight || canvas.parentElement.clientHeight;
      renderer.setSize(w, h, false);
      camera.aspect = w / h;
      baseZ = camera.aspect < 0.8 ? 14.5 : 10;
      camera.position.z = baseZ;
      camera.updateProjectionMatrix();
    }
    window.addEventListener("resize", resize);
    resize();

    /* visibility gating */
    let visible = true;
    new IntersectionObserver((es) => { visible = es[0].isIntersecting; }).observe(
      document.getElementById("hero")
    );

    const clock = new THREE.Clock();
    function frame() {
      requestAnimationFrame(frame);
      if (!visible) return; // note: no document.hidden check — headless/prerender still paints
      const dt = Math.min(clock.getDelta(), 0.05);
      const t = clock.elapsedTime;

      for (const s of sheets) {
        s.t += dt * s.speed;
        if (s.t > 1) s.t -= 1;
        const tt = s.t;
        s.mesh.position.set(
          Math.sin(tt * Math.PI * 2.1 + s.phase) * s.sway,
          (tt - 0.5) * 7.0 - 0.4,
          -4.5 + tt * 6.5
        );
        s.mesh.rotation.set(
          Math.sin(t * 0.7 + s.phase) * 0.35,
          Math.sin(tt * Math.PI * 2.1 + s.phase) * 0.7 + s.tilt,
          Math.cos(t * 0.5 + s.phase) * 0.2
        );
      }

      heroDoc.position.y = 0.15 + Math.sin(t * 0.9) * 0.22;
      heroDoc.rotation.y = Math.sin(t * 0.45) * 0.38;
      heroDoc.rotation.x = Math.cos(t * 0.6) * 0.08;
      ring.rotation.z = t * 0.25;
      ring2.rotation.z = -t * 0.18;

      const pa = pgeo.attributes.position;
      for (let i = 0; i < P; i++) {
        let y = pa.getY(i) + dt * 0.14;
        if (y > 5.5) y = -5.5;
        pa.setY(i, y);
        pa.setX(i, pa.getX(i) + Math.sin(t * 0.6 + seed[i]) * dt * 0.1);
      }
      pa.needsUpdate = true;

      tx += (mx * 1.15 - tx) * 0.045;
      ty += (my * 0.75 - ty) * 0.045;
      camera.position.x = tx;
      camera.position.y = 0.4 - ty;
      camera.lookAt(tx * 0.4, 0.1 - ty * 0.4, 0);

      renderer.render(scene, camera);
    }

    if (reduced) { resize(); renderer.render(scene, camera); }
    else frame();
  }
})();
