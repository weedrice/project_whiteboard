<script setup lang="ts">
import { computed } from 'vue'
import { useServerDay } from '@/composables/useServerDay'

const today = useServerDay()
const season = computed(() => {
  const [, month, day] = today.value.split('-')
  switch (month) {
    case '01': return 'new-year'
    case '03':
    case '04': return 'spring'
    case '07':
    case '08': return 'summer'
    case '10': return day === '31' ? 'halloween' : null
    case '12': return 'winter'
    default: return null
  }
})

const showAccessory = computed(() => {
  if (!season.value || season.value === 'new-year') return false
  if (season.value !== 'winter') return true

  // Use the KST calendar date, independent of the viewer's local weekday.
  const [year, , day] = today.value.split('-').map(Number)
  const christmas = new Date(Date.UTC(year, 11, 25))
  const monday = 25 - (christmas.getUTCDay() + 6) % 7
  return day >= monday && day < monday + 7
})
</script>

<template>
  <template v-if="season">
    <span aria-hidden="true" class="logo-particles" :data-season="season">
      <template v-if="season === 'new-year'">
        <i v-for="n in 5" :key="n" class="firework" />
      </template>
      <template v-else-if="season === 'summer'">
        <i v-for="n in 6" :key="n" class="droplet" />
      </template>
    </span>
    <span v-if="showAccessory" aria-hidden="true" class="logo-accessory" :data-season="season" />
  </template>
</template>

<style scoped>
.logo-accessory,
.logo-particles {
  position: absolute;
  pointer-events: none;
  top: calc(50% - 2rem);
  height: 4rem;
}

/* The symbol occupies the same first 2rem in both wordmarks. */
.logo-accessory {
  z-index: 1;
  left: -0.5rem;
  width: 2.5rem;
  background: no-repeat center top / contain;
}

.logo-accessory[data-season='spring'] { background-image: url('@/assets/noviis-blossom.svg'); }
.logo-accessory[data-season='summer'] { background-image: url('@/assets/noviis-shades.svg'); }
.logo-accessory[data-season='halloween'] { background-image: url('@/assets/noviis-witch-hat.svg'); }
.logo-accessory[data-season='winter'] { background-image: url('@/assets/noviis-santa-hat.svg'); }

.logo-particles {
  z-index: -1;
  inset-inline: -0.5rem;
  overflow: hidden;
}

.firework,
.droplet {
  position: absolute;
  translate: -50% -50%;
}

.firework {
  width: 1.25rem;
  aspect-ratio: 1;
}

.firework:nth-child(1) { left: 10%; top: 17%; color: #ff5c79; --delay: -0.7s; }
.firework:nth-child(2) { left: 44%; top: 18%; color: #ffa316; --delay: -0.32s; width: 1.45rem; }
.firework:nth-child(3) { left: 86%; top: 83%; color: #ff5c79; --delay: -2.54s; }
.firework:nth-child(4) { left: 26%; top: 83%; color: #03b7db; --delay: -2.1s; width: 1.1rem; }
.firework:nth-child(5) { left: 90%; top: 19%; color: #a16bfc; --delay: -1.28s; }

.firework::after,
.droplet::before,
.logo-particles[data-season='spring']::before,
.logo-particles[data-season='halloween']::before,
.logo-particles[data-season='winter']::before,
.logo-particles[data-season='winter']::after {
  content: '';
  position: absolute;
  inset: 0;
}

.firework::after {
  background: currentColor;
  mask: url('@/assets/noviis-fireworks.svg') center / contain no-repeat;
}

/* With reduced motion each drop rests at the apex of its arc. */
.droplet {
  width: 0.42rem;
  aspect-ratio: 5 / 7;
  transform: translateX(calc(var(--travel) / 2));
}

.droplet:nth-child(1) { left: 24%; top: 39%; --travel: 1.8rem; --rise: -1.18rem; --delay: -0.7s; }
.droplet:nth-child(2) { left: 25%; top: 39%; --travel: 2.8rem; --rise: -0.7rem; --delay: -0.61s; width: 0.28rem; }
.droplet:nth-child(3) { left: calc(100% - 2.1rem); top: 39%; --travel: 0.68rem; --rise: -1.04rem; --delay: -2.44s; }
.droplet:nth-child(4) { left: calc(100% - 2.1rem); top: 39%; --travel: 1.45rem; --rise: -0.72rem; --delay: -2.36s; width: 0.29rem; }
.droplet:nth-child(5) { left: 32%; top: 91%; --travel: -1.55rem; --rise: -0.6rem; --delay: -1.63s; width: 0.32rem; }
.droplet:nth-child(6) { left: 59%; top: 37%; --travel: -1.42rem; --rise: -1rem; --delay: -1.48s; }

.droplet::before {
  background: url('@/assets/noviis-drop.svg') center / contain no-repeat;
  transform: translateY(var(--rise)) rotate(25deg);
}

.droplet:nth-child(n+5)::before {
  scale: -1 1;
}

.logo-particles[data-season='halloween']::before {
  background: url('@/assets/noviis-bats.svg') center / 100% 100%;
}

/* Two identical tiles make the loop seamless as each layer falls one tile. */
.logo-particles[data-season='spring']::before {
  top: -100%;
  background: url('@/assets/noviis-petals.svg') center top / 100% 50% repeat-y;
}

.logo-particles[data-season='winter']::before,
.logo-particles[data-season='winter']::after {
  top: -100%;
  background: color-mix(in srgb, var(--nv-accent) 60%, var(--nv-surface));
  mask: url('@/assets/noviis-snow.svg') center top / 100% 50% repeat-y;
}

.logo-particles[data-season='winter']::after {
  opacity: 0.65;
  scale: -1 1;
  mask-position: center 1.5rem;
}

@media (prefers-reduced-motion: no-preference) {
  .firework {
    animation: launch 2.7s linear var(--delay) infinite;
  }

  .firework::before {
    content: '';
    position: absolute;
    left: 50%;
    top: 50%;
    translate: -50% -50%;
    width: 0.14rem;
    aspect-ratio: 1;
    border-radius: 50%;
    background: currentColor;
    animation: sparks 2.7s ease-out var(--delay) infinite;
  }

  .firework::after {
    animation: burst 2.7s ease-out var(--delay) infinite;
  }

  /* Linear travel on X and acceleration on Y give each drop its own arc. */
  .droplet {
    animation: travel 2.7s linear var(--delay) infinite;
  }

  .droplet::before {
    animation: splash 2.7s linear var(--delay) infinite;
  }

  .droplet::after {
    content: '';
    position: absolute;
    top: 50%;
    left: 50%;
    translate: -50% -50%;
    width: 0.95rem;
    height: 0.24rem;
    border-radius: 50%;
    border: 0.075rem solid #09b5eb;
    animation: ripple 2.7s ease-out var(--delay) infinite;
  }

  .logo-particles[data-season='spring']::before {
    animation: drift 6s linear infinite;
  }

  .logo-particles[data-season='halloween']::before {
    animation: flutter 3.8s ease-in-out infinite alternate;
  }

  .logo-particles[data-season='winter']::before {
    animation: drift 5s linear infinite;
  }

  .logo-particles[data-season='winter']::after {
    animation: drift 8s linear infinite;
  }
}

@keyframes launch {
  0% { transform: translateY(1.3rem); opacity: 0; }
  5% { opacity: 1; }
  11% { transform: translateY(0); opacity: 1; }
  31% { opacity: 1; }
  49%, 100% { transform: translateY(0.09rem); opacity: 0; }
}

@keyframes sparks {
  0%, 9% { transform: scaleY(2.8); box-shadow: 0 0.09rem 0.04rem currentColor; }
  10% { transform: scale(1); box-shadow: none; }
  28%, 100% {
    transform: scale(0.76);
    box-shadow:
      0.84rem 0.16rem, 0.42rem 0.65rem, -0.17rem 0.79rem, -0.65rem 0.4rem,
      -0.8rem -0.16rem, -0.43rem -0.65rem, 0.17rem -0.74rem, 0.65rem -0.43rem;
  }
}

@keyframes burst {
  0%, 10% { transform: scale(0); }
  16% { transform: scale(0.92); opacity: 1; }
  23% { opacity: 1; }
  37%, 100% { transform: scale(1.08); opacity: 0; }
}

@keyframes travel {
  from { transform: translateX(0); }
  40%, 100% { transform: translateX(var(--travel)); }
}

@keyframes splash {
  0% { opacity: 0; transform: translateY(0) rotate(155deg) scale(0.45); animation-timing-function: ease-out; }
  4% { opacity: 1; }
  20% { transform: translateY(var(--rise)) rotate(75deg); animation-timing-function: ease-in; }
  36% { opacity: 1; }
  40%, 100% { opacity: 0; transform: translateY(0) rotate(0deg) scale(0.7); }
}

@keyframes ripple {
  0%, 38% { opacity: 0; transform: scale(0.15); }
  40% { opacity: 1; }
  54%, 100% { opacity: 0; transform: scale(1.3); }
}

@keyframes drift {
  0% { transform: translate(0, 0); }
  50% { transform: translate(0.25rem, 25%); }
  100% { transform: translate(0, 50%); }
}

@keyframes flutter {
  from { transform: translate(-0.15rem, 0.1rem) rotate(-2deg); }
  to { transform: translate(0.15rem, -0.1rem) rotate(2deg); }
}
</style>
