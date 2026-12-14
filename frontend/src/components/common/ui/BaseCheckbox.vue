<template>
    <div
        class="grid min-h-11 grid-cols-[2.75rem_minmax(0,1fr)] items-start"
        :class="[$attrs.class, disabled ? 'opacity-50' : '']"
    >
        <label
            class="flex h-11 w-11 items-center justify-center rounded-md focus-within:ring-2 focus-within:ring-[var(--nv-focus)] focus-within:ring-offset-2 focus-within:ring-offset-[var(--nv-surface)]"
            :class="disabled ? 'cursor-not-allowed' : 'cursor-pointer'"
        >
            <input v-bind="{ ...$attrs, class: undefined }" :id="checkboxId" type="checkbox" :checked="checked" @change="updateValue" :disabled="disabled"
                class="nv-checkbox h-4 w-4 rounded"
                :aria-describedby="describedBy"
                :class="[inputClass, disabled ? 'cursor-not-allowed' : 'cursor-pointer']" />
        </label>
        <div class="min-w-0 py-2.5 text-sm">
            <label :for="checkboxId" class="font-medium nv-text-muted" :class="[labelClass, disabled ? 'cursor-not-allowed' : 'cursor-pointer']">
                {{ label }}
            </label>
            <p v-if="description" :id="descriptionId" class="nv-text-subtle">{{ description }}</p>
        </div>
    </div>
</template>

<script setup lang="ts">
import { computed, useAttrs, useId } from 'vue'

defineOptions({
    inheritAttrs: false
})

const props = withDefaults(defineProps<{
    id?: string
    label?: string
    description?: string
    /** Boolean for single checkbox, or pass array + value for multi-select (checked = value in array) */
    modelValue?: boolean | unknown[]
    /** When set, modelValue is treated as array of selected values (multi-select mode) */
    value?: unknown
    disabled?: boolean
    labelClass?: string
    inputClass?: string
}>(), {
    label: '',
    description: '',
    modelValue: false,
    value: undefined,
    disabled: false,
    labelClass: '',
    inputClass: ''
})

const generatedId = useId()
const checkboxId = computed(() => props.id ?? generatedId)
const descriptionId = computed(() => `${checkboxId.value}-description`)
const attrs = useAttrs()
const describedBy = computed(() => [
    attrs['aria-describedby'],
    props.description ? descriptionId.value : undefined,
].filter(Boolean).join(' ') || undefined)

const emit = defineEmits<{
    (e: 'update:modelValue', value: boolean | unknown[]): void
}>()

const isArrayMode = computed(() => props.value !== undefined && Array.isArray(props.modelValue))

const checked = computed(() => {
    if (isArrayMode.value && Array.isArray(props.modelValue)) {
        return props.modelValue.includes(props.value)
    }
    return Boolean(props.modelValue)
})

const updateValue = (event: Event) => {
    const target = event.target as HTMLInputElement
    if (isArrayMode.value && Array.isArray(props.modelValue)) {
        const arr = [...props.modelValue]
        const idx = arr.indexOf(props.value)
        if (target.checked) {
            if (idx === -1) arr.push(props.value)
        } else {
            if (idx !== -1) arr.splice(idx, 1)
        }
        emit('update:modelValue', arr)
    } else {
        emit('update:modelValue', target.checked)
    }
}
</script>
