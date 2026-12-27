<script setup lang="ts">
defineProps<{ page: number; hasNext: boolean; busy: boolean }>()
defineEmits<{ change: [page: number] }>()
</script>

<template>
  <div class="pagination">
    <button class="secondary" :disabled="busy || !page" @click="$emit('change', page - 1)">
      上一頁
    </button>
    <span>第 {{ page + 1 }} 頁</span>
    <button class="secondary" :disabled="busy || !hasNext" @click="$emit('change', page + 1)">
      下一頁
    </button>
  </div>
</template>
