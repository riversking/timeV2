export interface ChartSeries {
  name: string;
  data: number[];
}

export interface ChartData {
  type: string;
  title?: string;
  categories: string[];
  series: ChartSeries[];
}

const CHART_COLORS = ["#6366f1", "#f97316", "#10b981", "#0ea5e9"];

export function chartColor(index: number): string {
  return CHART_COLORS[index % CHART_COLORS.length];
}

export function chartPct(chart: ChartData, index: number, value: number): number {
  const max = Math.max(1, ...chart.series.map((series) => Number(series.data?.[index]) || 0));
  return Math.min(100, Math.max(4, ((Number(value) || 0) / max) * 100));
}

export function formatChartValue(value: number): string {
  const num = Number(value) || 0;
  return Number.isInteger(num) ? String(num) : num.toFixed(1);
}
