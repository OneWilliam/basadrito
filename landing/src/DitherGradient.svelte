<script>
  import { onMount } from 'svelte'

  let { preset } = $props()
  let canvas
  const bayer = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5]
  const palette = [
    [10, 7, 10], [31, 8, 15], [61, 9, 22], [101, 13, 31],
    [155, 17, 41], [207, 29, 54], [246, 68, 74], [255, 125, 111], [255, 190, 167],
  ]

  onMount(() => {
    const ctx = canvas.getContext('2d', { alpha: false })
    if (!ctx) return

    const motion = matchMedia('(prefers-reduced-motion: reduce)')
    const hero = preset === 'hero'
    let frame = 0
    let lastTime = -Infinity
    let time = 0
    let image
    let inView = true

    function paint(t) {
      if (!image) return
      const { width, height, data } = image
      const drift = Math.sin(t * .51)
      const swell = Math.sin(t * .34 + .8)
      for (let x = 0; x < width; x++) {
        const u = x / Math.max(1, width - 1)
        const wave = .79 + .18 * Math.sin(u * 5.3 + .35 + .31 * drift) + .058 * Math.sin(u * 13 + 1.8)
        const wave2 = .61 + .22 * Math.sin(u * 4.9 + 1.23 - .23 * swell)
        const thickness = .073 + .027 * Math.cos(u * 5.4 + .5)
        const spill = .58 + .62 * (2 * u - 1) ** 2
        const column = .20 * Math.exp(-((u - .76 - .10 * drift) ** 2) * 63)
        for (let y = 0; y < height; y++) {
          const v = y / Math.max(1, height - 1)
          let intensity
          if (hero) {
            const ribbon = Math.exp(-(((v - wave) / thickness) ** 2))
            const halo = .27 * Math.exp(-(((v - wave2) / .16) ** 2))
            const beam = column * Math.exp(-(((v - .21) / .47) ** 2))
            intensity = (ribbon * .88 + halo) * spill + beam
          } else {
            const signal = v - .63 - .22 * Math.sin(u * 5.5 + 1)
            intensity = .18 + Math.exp(-((signal / .24) ** 2)) * (.24 + .56 * u)
          }
          const tone = Math.min(palette.length - 1, intensity * (palette.length - 1))
          const band = Math.floor(tone)
          const threshold = (bayer[(y & 3) * 4 + (x & 3)] + .5) / 16
          const color = palette[Math.min(palette.length - 1, band + (tone - band > threshold ? 1 : 0))]
          const pixel = (y * width + x) * 4
          data[pixel] = color[0]
          data[pixel + 1] = color[1]
          data[pixel + 2] = color[2]
          data[pixel + 3] = 255
        }
      }
      ctx.putImageData(image, 0, 0)
    }

    function resize() {
      if (!canvas.clientWidth || !canvas.clientHeight) return
      const scale = Math.max(3, canvas.clientWidth / 440)
      const width = Math.max(1, Math.ceil(canvas.clientWidth / scale))
      const height = Math.max(1, Math.ceil(canvas.clientHeight / scale))
      if (!image || image.width !== width || image.height !== height) {
        canvas.width = width
        canvas.height = height
        image = ctx.createImageData(width, height)
        paint(time)
      }
    }

    function tick(now) {
      if (now - lastTime >= 70) {
        time += .07
        paint(time)
        lastTime = now
      }
      frame = requestAnimationFrame(tick)
    }

    function syncMotion() {
      cancelAnimationFrame(frame)
      if (motion.matches) {
        time = 0
        paint(time)
      } else if (hero && inView && !document.hidden) {
        lastTime = -Infinity
        frame = requestAnimationFrame(tick)
      }
    }

    resize()
    const sizeObserver = new ResizeObserver(resize)
    const intersectionObserver = new IntersectionObserver(([entry]) => {
      inView = entry.isIntersecting
      syncMotion()
    })
    sizeObserver.observe(canvas)
    intersectionObserver.observe(canvas)
    motion.addEventListener('change', syncMotion)
    document.addEventListener('visibilitychange', syncMotion)
    syncMotion()

    return () => {
      cancelAnimationFrame(frame)
      sizeObserver.disconnect()
      intersectionObserver.disconnect()
      motion.removeEventListener('change', syncMotion)
      document.removeEventListener('visibilitychange', syncMotion)
    }
  })
</script>

<canvas class="art" bind:this={canvas} aria-hidden="true"></canvas>

<style>
  .art {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    image-rendering: pixelated;
    pointer-events: none;
    z-index: -1;
  }
</style>
