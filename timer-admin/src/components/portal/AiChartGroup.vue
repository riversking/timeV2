<template>
  <div class="ai-chart">
    <div class="ai-chart-head">{{ chart.title || "数据对比" }}</div>
    <div class="ai-chart-legend">
      <span v-for="(series, si) in chart.series" :key="series.name">
        <i :style="{ background: chartColor(si) }"></i>{{ series.name }}
      </span>
    </div>
    <div class="ai-chart-plot">
      <div
        v-for="(cat, ci) in chart.categories"
        :key="`${cat}-${ci}`"
        class="ai-chart-group"
      >
        <div class="ai-chart-bars">
          <div
            v-for="(series, si) in chart.series"
            :key="series.name"
            class="ai-chart-col"
          >
            <span class="ai-chart-val">{{ formatChartValue(series.data?.[ci] ?? 0) }}</span>
            <div
              class="ai-chart-bar"
              :style="{
                height: chartPct(chart, ci, series.data?.[ci] ?? 0) + '%',
                background: chartColor(si),
              }"
            />
          </div>
        </div>
        <span class="ai-chart-cat">{{ cat }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { chartColor, chartPct, formatChartValue, type ChartData } from "@/utils/portal/aiChart";

const props = defineProps<{
  chart: ChartData;
}>();
</script>

<style scoped src="./AiChartGroup.css"></style>
