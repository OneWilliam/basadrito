<script>
  import { onMount } from 'svelte'

  let { preset } = $props()
  let canvas

  // An ordered 4 × 4 threshold distributes transitions across whole pixels.
  const bayer = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5]
  const palettes = {
    sky: [[7, 17, 40], [13, 35, 65], [18, 56, 91], [25, 80, 110], [52, 112, 130]],
    distant: [[25, 73, 101], [43, 107, 126], [64, 136, 146], [100, 163, 159]],
    near: [[7, 23, 30], [10, 43, 53], [21, 62, 75], [41, 92, 101]],
    signal: [[12, 25, 42], [18, 48, 69], [29, 73, 93], [61, 115, 128]],
  }

  const clamp = (value) => Math.max(0, Math.min(1, value))
  function pick(palette, value, threshold) {
    const level = Math.min(palette.length - 1, clamp(value) * (palette.length - 1))
    const index = Math.floor(level)
    return palette[Math.min(palette.length - 1, index + (level - index > threshold ? 1 : 0))]
  }

  function paint() {
    const context = canvas.getContext('2d')
    if (!context) return
    const width = Math.max(1, Math.ceil(canvas.clientWidth / 2))
    const height = Math.max(1, Math.ceil(canvas.clientHeight / 2))
    canvas.width = width
    canvas.height = height
    const image = context.createImageData(width, height)
    const isSignal = preset === 'signal'
    const contour = Array.from({ length: width }, (_, x) => {
      const u = x / width
      return {
        distant: 0.72 + Math.sin(u * 7 + 0.35) * 0.095 + Math.sin(u * 21) * 0.05 + Math.sin(u * 58) * 0.011,
        near: 0.89 - Math.cos(u * 8 + 0.3) * 0.115 + Math.sin(u * 16 - 0.4) * 0.03,
      }
    })
    for (let y = 0; y < height; y++) {
      const v = y / height
      for (let x = 0; x < width; x++) {
        const u = x / width
        const ridge = contour[x]
        const threshold = (bayer[(y & 3) * 4 + (x & 3)] + 0.5) / 16
        let color
        if (isSignal) {
          color = pick(palettes.signal, u * 0.64 + Math.sin(v * 18 + u * 9) * 0.21 - v * 0.17, threshold)
        } else if (v > ridge.near) {
          color = pick(palettes.near, (1 - v) * 2.7 + Math.sin(u * 12 + v * 24) * 0.14, threshold)
        } else if (v > ridge.distant) {
          color = pick(palettes.distant, (1 - v) * 2.45 + Math.sin(u * 19 + v * 18) * 0.14, threshold)
        } else {
          const glow = Math.exp(-((u - 0.71) ** 2) * 11 - ((v - 0.73) ** 2) * 13)
          color = pick(palettes.sky, v * 0.72 + glow * 0.41 + Math.sin(u * 11 + v * 15) * 0.035, threshold)
        }
        const pixel = (y * width + x) * 4
        image.data[pixel] = color[0]
        image.data[pixel + 1] = color[1]
        image.data[pixel + 2] = color[2]
        image.data[pixel + 3] = 255
      }
    }
    context.putImageData(image, 0, 0)
  }

  onMount(() => {
    paint()
    const observer = new ResizeObserver(paint)
    observer.observe(canvas)
    return () => observer.disconnect()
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
    z-index: -1;
  }
</style>
