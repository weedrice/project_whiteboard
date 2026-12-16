<script setup lang="ts">
import { computed } from 'vue'
import { useServerDay } from '@/composables/useServerDay'

const today = useServerDay()
const isDecember = computed(() => today.value.slice(5, 7) === '12')
</script>

<template>
  <template v-if="isDecember">
    <span aria-hidden="true" class="winter-snow" />
    <span aria-hidden="true" class="winter-hat" />
  </template>
</template>

<style scoped>
.winter-hat,
.winter-snow {
  position: absolute;
  pointer-events: none;
  top: calc(50% - 2rem);
}

/* The symbol occupies the same first 2rem in both wordmarks. */
.winter-hat {
  z-index: 1;
  left: -0.5rem;
  width: 2.5rem;
  height: 2rem;
  background: url('@/assets/noviis-santa-hat.svg') no-repeat center / contain;
}

.winter-snow {
  z-index: -1;
  inset-inline: -0.5rem;
  height: 4rem;
  overflow: hidden;
  color: color-mix(in srgb, var(--nv-accent) 60%, var(--nv-surface));
}

/* Two identical tiles make the loop seamless as each layer falls one tile. */
.winter-snow::before,
.winter-snow::after {
  content: '';
  position: absolute;
  inset: -100% 0 0;
  background: currentColor;
  mask: url('@/assets/noviis-snow.svg') center top / 100% 50% repeat-y;
}

.winter-snow::after {
  opacity: 0.65;
  scale: -1 1;
  mask-position: center 1.5rem;
}

@media (prefers-reduced-motion: no-preference) {
  .winter-snow::before {
    animation: snowfall 5s linear infinite;
  }

  .winter-snow::after {
    animation: snowfall 8s linear infinite;
  }
}

@keyframes snowfall {
  0% { transform: translate(0, 0); }
  50% { transform: translate(0.25rem, 25%); }
  100% { transform: translate(0, 50%); }
}
</style>
