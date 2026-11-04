<template>
  <div class="flex flex-col items-center gap-1">
    <el-tag :type="report.confirmedAt ? 'success' : 'info'" :title="report.confirmedBy || ''">
      {{ t(report.confirmedAt ? 'productionEntry.confirmation.confirmed' : 'productionEntry.confirmation.pending') }}
    </el-tag>
    <time v-if="showTime && report.confirmedAt" :datetime="report.confirmedAt" class="whitespace-nowrap text-xs text-slate-500">{{ formatConfirmationTime(report.confirmedAt) }}</time>
  </div>
</template>

<script setup>
import { useI18n } from '@/i18n'
import { formatConfirmationTime } from '@/composables/useReportConfirmation'

defineProps({ report: { type: Object, required: true }, showTime: { type: Boolean, default: true } })
const { t } = useI18n()
</script>
