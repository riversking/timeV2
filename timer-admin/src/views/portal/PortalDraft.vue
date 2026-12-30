<template>
  <div class="portal-draft">
    <div class="page-header">
      <div>
        <h1 class="page-title">选秀</h1>
        <p class="page-sub">
          {{ meta.displayName || "NBA Draft" }}
          <span v-if="draftDate"> · {{ draftDate }}</span>
          <span v-if="meta.status"> · {{ meta.status }}</span>
          <span v-if="meta.updated" class="updated">更新于 {{ meta.updated }}</span>
        </p>
      </div>
      <div class="main-tabs">
        <button
          v-for="tab in tabs"
          :key="tab.key"
          class="filter-btn"
          :class="{ active: activeTab === tab.key }"
          @click="activeTab = tab.key"
        >
          {{ tab.label }}
        </button>
      </div>
    </div>

    <div v-loading="loading" class="draft-body">
      <!-- Draftcast：选秀大会信息 + 选秀资讯 -->
      <section v-if="activeTab === 'draftcast'" class="tab-panel">
        <div class="info-cards">
          <div class="info-card">
            <span class="info-label">届次</span>
            <b>{{ meta.displayName || "-" }}</b>
          </div>
          <div class="info-card">
            <span class="info-label">轮次</span>
            <b>{{ meta.rounds || 2 }} 轮</b>
          </div>
          <div class="info-card">
            <span class="info-label">开选时间</span>
            <b>{{ draftDate || "-" }}</b>
          </div>
          <div class="info-card">
            <span class="info-label">状态</span>
            <b>{{ meta.status || "-" }}</b>
          </div>
        </div>

        <div class="panel-block mock-block">
          <div class="news-toolbar">
            <div class="block-title">首轮模拟选秀</div>
            <a
              v-if="previewSource?.url"
              :href="previewSource.url"
              target="_blank"
              rel="noopener"
              class="mock-source"
            >
              ESPN Mock Draft →
            </a>
          </div>
          <div v-if="mockPicks.length" class="mock-list">
            <div v-for="pick in mockPicks" :key="pick.pick" class="mock-row">
              <span class="pick-no">{{ pick.pick }}</span>
              <img v-if="pick.teamLogo" :src="pick.teamLogo" class="pick-logo" alt="" @error="onImgError" />
              <span class="mock-team">{{ pick.teamAbbr || pick.teamLine }}</span>
              <div class="mock-main">
                <span class="mock-player">{{ pick.player || "待定" }}</span>
                <span class="mock-meta">
                  {{ [pick.position, pick.college].filter(Boolean).join(" · ") }}
                </span>
                <span class="mock-blurb" :title="pick.blurb">{{ pick.blurb }}</span>
              </div>
            </div>
          </div>
          <el-empty v-else description="暂无模拟选秀数据" :image-size="70" />
        </div>

        <div class="panel-block news-block">
          <div class="news-toolbar">
            <div class="block-title">选秀资讯</div>
            <span class="news-count">{{ news.length }} 条</span>
          </div>
          <div v-if="news.length" class="news-grid">
            <article v-for="item in news" :key="item.id" class="news-card" @click="openNews(item)">
              <div class="news-img-box">
                <img v-if="item.image" :src="item.image" class="news-img" loading="lazy" alt="" @error="onImgError" />
                <div v-else class="news-img-placeholder">🏀</div>
              </div>
              <div class="news-body">
                <h3 class="news-title">{{ item.title }}</h3>
                <p class="news-desc">{{ item.description }}</p>
                <span class="news-time">{{ formatNewsTime(item.published) }}</span>
              </div>
            </article>
          </div>
          <el-empty v-else description="暂无选秀资讯" :image-size="70" />
        </div>
      </section>

      <!-- Rounds -->
      <section v-else-if="activeTab === 'rounds'" class="tab-panel">
        <div class="season-switch">
          <span class="season-label">选秀届次</span>
          <el-select
            v-model="selectedSeason"
            size="small"
            class="season-select"
            placeholder="选择届次"
            @change="onSeasonChange"
          >
            <el-option
              v-for="item in seasons"
              :key="item.season"
              :label="`${item.season} 届`"
              :value="item.season"
            />
          </el-select>
          <span v-if="selectedSeason" class="season-hint">{{ selectedSeason }} 届选秀</span>
        </div>
        <div class="round-switch">
          <button
            v-for="round in rounds"
            :key="round.number"
            class="filter-btn small"
            :class="{ active: activeRound === round.number }"
            @click="activeRound = round.number"
          >
            {{ roundLabel(round) }}
          </button>
        </div>
        <div v-if="activePicks.length" class="round-grid">
          <div
            v-for="pick in activePicks"
            :key="pick.overall"
            class="round-card"
            :class="{ expanded: expandedOverall === pick.overall }"
          >
            <div class="round-item" :class="{ clickable: !!pick.athleteId }" @click="togglePick(pick)">
              <span class="pick-no">{{ pick.overall }}</span>
              <img v-if="pick.teamLogo" :src="pick.teamLogo" class="pick-logo" alt="" @error="onImgError" />
              <div class="round-main">
                <span class="round-team">{{ pick.teamName || pick.teamAbbr || "TBD" }}</span>
                <span class="round-player" :class="{ undecided: !pick.athleteName }">
                  {{ pick.athleteName || "待选秀" }}
                </span>
              </div>
              <span v-if="pick.tradeNote || pick.traded" class="pick-tag trade-tag">
                <span class="trade-arrows">⇄</span>{{ pick.tradeNote || "交易签" }}
              </span>
              <span v-if="pick.athleteId" class="pick-arrow" :class="{ open: expandedOverall === pick.overall }">
                ▾
              </span>
            </div>
            <el-collapse-transition>
              <div v-if="expandedOverall === pick.overall" class="pick-detail">
                <div v-if="detailLoading" class="detail-tip">正在加载球员资料…</div>
                <div v-else-if="detailError" class="detail-tip error">{{ detailError }}</div>
                <template v-else-if="activeDetail">
                  <div class="detail-head">
                    <img
                      v-if="activeDetail.headshot"
                      :src="activeDetail.headshot"
                      class="detail-headshot"
                      alt=""
                      @error="onImgError"
                    />
                    <div class="detail-bio">
                      <div class="detail-name">
                        {{ activeDetail.name }}
                        <span v-if="activeDetail.position" class="detail-pos">{{ activeDetail.position }}</span>
                      </div>
                      <div class="detail-meta">
                        <span v-if="activeDetail.college">
                          <img
                            v-if="activeDetail.collegeLogo"
                            :src="activeDetail.collegeLogo"
                            class="detail-college-logo"
                            alt=""
                            @error="onImgError"
                          />
                          {{ activeDetail.college }}
                        </span>
                        <span v-if="activeDetail.height">{{ activeDetail.height }}</span>
                        <span v-if="activeDetail.weight">{{ activeDetail.weight }}</span>
                      </div>
                      <div v-if="activeDetail.overallRank || activeDetail.positionRank" class="detail-ranks">
                        <span v-if="activeDetail.overallRank" class="rank-chip">
                          综合排名 #{{ activeDetail.overallRank }}
                        </span>
                        <span v-if="activeDetail.positionRank" class="rank-chip">
                          位置排名 #{{ activeDetail.positionRank }}
                        </span>
                      </div>
                    </div>
                  </div>
                  <div v-if="activeDetail.sections?.length" class="detail-sections">
                    <div v-for="section in activeDetail.sections" :key="section.key" class="detail-section">
                      <div class="section-title">{{ section.title }}</div>
                      <p v-for="(para, idx) in section.paragraphs" :key="idx" class="section-para">
                        <b v-if="para.label" class="para-label">{{ para.label }}：</b>{{ para.text }}
                      </p>
                      <div v-if="section.links?.length" class="section-links">
                        <a
                          v-for="link in section.links"
                          :key="link.url"
                          :href="link.url"
                          target="_blank"
                          rel="noopener"
                          class="section-link"
                        >
                          {{ link.text }} →
                        </a>
                      </div>
                    </div>
                  </div>
                  <div v-else class="detail-tip">暂无该球员的选秀评析</div>
                </template>
              </div>
            </el-collapse-transition>
          </div>
        </div>
        <el-empty v-else description="该轮次暂无数据" :image-size="70" />
      </section>

      <!-- Best Available -->
      <section v-else-if="activeTab === 'best'" class="tab-panel">
        <div v-if="prospects.length" class="prospect-grid">
          <div v-for="(p, idx) in prospects" :key="p.id" class="prospect-card">
            <span class="prospect-rank">{{ idx + 1 }}</span>
            <div class="prospect-avatar">{{ (p.name || "?").charAt(0) }}</div>
            <div class="prospect-main">
              <span class="prospect-name">{{ p.name }}</span>
              <span class="prospect-meta">
                {{ p.position || "-" }}
                <template v-if="p.height"> · {{ p.height }}</template>
                <template v-if="p.weight"> · {{ p.weight }}</template>
              </span>
            </div>
          </div>
        </div>
        <el-empty v-else description="待选新秀名单尚未公布" :image-size="70" />
      </section>

      <!-- Teams -->
      <section v-else class="tab-panel">
        <div v-if="teams.length" class="team-grid">
          <div v-for="team in teams" :key="team.id" class="team-card" @click="openTeam(team)">
            <img v-if="team.logo" :src="team.logo" class="team-logo" loading="lazy" alt="" @error="onImgError" />
            <div class="team-main">
              <span class="team-name">{{ team.name }}</span>
              <span class="team-meta">
                <template v-if="team.record">{{ team.record }}</template>
                <template v-if="team.standing"> · {{ team.standing }}</template>
              </span>
            </div>
            <span class="team-picks">{{ team.pickCount }} 签</span>
          </div>
        </div>
        <el-empty v-else description="暂无球队数据" :image-size="70" />
      </section>
    </div>
    <NewsDetailDialog v-model="newsVisible" :news="currentNews" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import { getDraftAthlete, getDraftPage, getDraftSeasons } from "@/api/portal";
import NewsDetailDialog from "@/components/NewsDetailDialog.vue";

interface DraftPick {
  overall: number;
  round: number;
  traded: boolean;
  tradeNote: string;
  status: string;
  teamId: string;
  teamAbbr: string;
  teamName: string;
  teamLogo: string;
  athleteId: string;
  athleteName: string;
}

const router = useRouter();

const tabs = [
  { key: "draftcast", label: "选秀前瞻" },
  { key: "rounds", label: "轮次" },
  { key: "best", label: "待选新秀" },
  { key: "teams", label: "球队" },
];

const loading = ref(false);
const page = ref<any>(null);
const activeTab = ref("draftcast");
const activeRound = ref(1);
const seasons = ref<any[]>([]);
const selectedSeason = ref<number | null>(null);
const newsVisible = ref(false);
const currentNews = ref<any>(null);

const meta = computed(() => page.value?.meta || {});
const rounds = computed<any[]>(() => page.value?.rounds?.rounds || []);
const teams = computed<any[]>(() => page.value?.teams?.teams || []);
const prospects = computed<any[]>(() => page.value?.prospects?.prospects || []);
const news = computed<any[]>(() => page.value?.news?.news || []);

const previewSource = computed(() => page.value?.preview?.source || null);

const mockPicks = computed<any[]>(() => page.value?.preview?.picks || []);


const activePicks = computed<DraftPick[]>(() => {
  const round = rounds.value.find((r) => Number(r.number) === activeRound.value);
  return round?.picks || [];
});

const expandedOverall = ref<number | null>(null);
const loadingKey = ref<string | null>(null);
const athleteCache = reactive<Record<string, any>>({});
const errorMap = reactive<Record<string, string>>({});

const activePick = computed<DraftPick | null>(
  () => activePicks.value.find((p) => p.overall === expandedOverall.value) || null,
);
const activeKey = computed(() =>
  activePick.value?.athleteId ? `${selectedSeason.value}-${activePick.value.athleteId}` : "",
);
const activeDetail = computed<any>(() => (activeKey.value ? athleteCache[activeKey.value] || null : null));
const detailLoading = computed(() => !!activeKey.value && loadingKey.value === activeKey.value);
const detailError = computed(() => (activeKey.value ? errorMap[activeKey.value] || "" : ""));

const togglePick = async (pick: DraftPick) => {
  if (!pick.athleteId) return;
  if (expandedOverall.value === pick.overall) {
    expandedOverall.value = null;
    return;
  }
  expandedOverall.value = pick.overall;
  const key = `${selectedSeason.value}-${pick.athleteId}`;
  if (athleteCache[key]) return;
  loadingKey.value = key;
  try {
    const res = await getDraftAthlete(selectedSeason.value, String(pick.athleteId));
    if (res.code !== 200 || !res.data) {
      errorMap[key] = res.message || "加载球员资料失败";
      return;
    }
    delete errorMap[key];
    athleteCache[key] = res.data;
  } catch (error) {
    console.error("加载球员资料失败:", error);
    errorMap[key] = "加载球员资料失败";
  } finally {
    if (loadingKey.value === key) loadingKey.value = null;
  }
};

const draftDate = computed(() => {
  const raw = meta.value.startDate;
  if (!raw) return "";
  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) return raw;
  return date.toLocaleDateString("zh-CN", { year: "numeric", month: "long", day: "numeric" });
});

const roundLabel = (round: any) =>
  Number(round.number) === 1 ? "第 1 轮" : Number(round.number) === 2 ? "第 2 轮" : `第 ${round.number} 轮`;

const loadSeasons = async () => {
  try {
    const res = await getDraftSeasons();
    if (res.code === 200) {
      seasons.value = res.data?.seasons || [];
    }
  } catch (error) {
    console.error("加载选秀届次失败:", error);
  }
};

const load = async (season?: number) => {
  loading.value = true;
  expandedOverall.value = null;
  try {
    const res = await getDraftPage(season ?? selectedSeason.value ?? undefined);
    if (res.code !== 200) {
      ElMessage.error(res.message || "加载选秀数据失败");
      return;
    }
    page.value = res.data || null;
    if (res.data?.season) {
      selectedSeason.value = Number(res.data.season);
    }
    if (rounds.value.length && !rounds.value.some((r) => Number(r.number) === activeRound.value)) {
      activeRound.value = Number(rounds.value[0].number);
    }
  } catch (error) {
    console.error("加载选秀数据失败:", error);
    ElMessage.error("加载选秀数据失败");
  } finally {
    loading.value = false;
  }
};

const formatNewsTime = (raw: string) => {
  if (!raw) return "";
  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) return raw;
  return date.toLocaleString("zh-CN", { hour12: false });
};

const openNews = (item: any) => {
  currentNews.value = {
    id: item.id,
    title: item.title,
    description: item.description,
    imageUrl: item.image,
    link: item.link,
    published: item.published,
  };
  newsVisible.value = true;
};

const openTeam = (team: any) => {
  const teamId = Number(team?.id);
  if (Number.isFinite(teamId) && teamId > 0) {
    router.push({ name: "PortalTeamDetail", params: { teamId: String(teamId) } });
  }
};

const onImgError = (e: Event) => {
  (e.target as HTMLImageElement).style.visibility = "hidden";
};

const onSeasonChange = (value: number) => {
  activeRound.value = 1;
  const target = seasons.value.find((item) => Number(item.season) === Number(value));
  if (target && !target.hasData) {
    ElMessage.info("该届数据首次加载，正在从 ESPN 同步，可能需要几十秒…");
  }
  load(Number(value));
};

onMounted(async () => {
  await loadSeasons();
  await load();
});
</script>

<style scoped>
.portal-draft {
  color: #e2e8f0;
}

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 22px;
  gap: 20px;
  flex-wrap: wrap;
}

.page-title {
  margin: 0 0 6px;
  font-size: 26px;
  font-weight: 800;
  color: #f1f5f9;
}

.page-sub {
  margin: 0;
  font-size: 13px;
  color: #94a3b8;
}

.page-sub .updated {
  margin-left: 10px;
  color: #64748b;
}

.main-tabs {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.filter-btn {
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: rgba(30, 41, 59, 0.6);
  color: #cbd5e1;
  border-radius: 999px;
  padding: 7px 16px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
}

.filter-btn.small {
  padding: 5px 13px;
  font-size: 12px;
}

.filter-btn:hover {
  border-color: rgba(251, 146, 60, 0.5);
  color: #fdba74;
}

.filter-btn.active {
  background: linear-gradient(135deg, #fb923c, #f97316);
  border-color: transparent;
  color: #0f172a;
  font-weight: 700;
}

.draft-body {
  min-height: 320px;
}

.info-cards {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 18px;
}

.info-card {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 12px;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.info-label {
  font-size: 12px;
  color: #94a3b8;
}

.info-card b {
  font-size: 15px;
  color: #f8fafc;
}

.panel-block {
  background: rgba(30, 41, 59, 0.55);
  border: 1px solid rgba(255, 255, 255, 0.07);
  border-radius: 14px;
  padding: 16px;
}

.block-title {
  font-size: 15px;
  font-weight: 700;
  color: #f1f5f9;
  margin-bottom: 12px;
}

.pick-no {
  width: 30px;
  flex-shrink: 0;
  font-weight: 800;
  color: #fb923c;
  font-size: 14px;
}

.pick-logo {
  width: 24px;
  height: 24px;
  object-fit: contain;
}

.round-player.undecided {
  color: #64748b;
}

.pick-tag {
  font-size: 11px;
  color: #fbbf24;
  border: 1px solid rgba(251, 191, 36, 0.4);
  border-radius: 999px;
  padding: 1px 8px;
  flex-shrink: 0;
}

.trade-tag {
  display: inline-flex;
  align-items: center;
  gap: 3px;
}

.trade-arrows {
  font-size: 12px;
  line-height: 1;
}

.season-switch {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.season-label {
  font-size: 13px;
  color: #94a3b8;
}

.season-select {
  width: 130px;
}

.season-hint {
  font-size: 12px;
  color: #64748b;
}

.round-switch {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
}

.round-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 8px;
  align-items: start;
}

.round-card {
  border-radius: 10px;
  background: rgba(30, 41, 59, 0.7);
  border: 1px solid rgba(255, 255, 255, 0.06);
  overflow: hidden;
  transition: border-color 0.15s;
}

.round-card.expanded {
  border-color: rgba(251, 146, 60, 0.5);
}

.round-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
}

.round-item.clickable {
  cursor: pointer;
}

.round-item.clickable:hover {
  background: rgba(251, 146, 60, 0.06);
}

.round-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.pick-arrow {
  font-size: 12px;
  color: #64748b;
  flex-shrink: 0;
  transition: transform 0.2s, color 0.2s;
}

.pick-arrow.open {
  transform: rotate(180deg);
  color: #fb923c;
}

.pick-detail {
  padding: 0 14px 14px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
}

.detail-tip {
  padding: 14px 0;
  font-size: 12px;
  color: #94a3b8;
}

.detail-tip.error {
  color: #f87171;
}

.detail-head {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 0;
}

.detail-headshot {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  object-fit: cover;
  object-position: top center;
  background: rgba(15, 23, 42, 0.8);
  border: 1px solid rgba(251, 146, 60, 0.35);
  flex-shrink: 0;
}

.detail-bio {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
}

.detail-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 800;
  color: #f8fafc;
}

.detail-pos {
  font-size: 11px;
  font-weight: 700;
  color: #fdba74;
  border: 1px solid rgba(251, 146, 60, 0.4);
  border-radius: 999px;
  padding: 1px 8px;
}

.detail-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: #94a3b8;
}

.detail-meta span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.detail-college-logo {
  width: 16px;
  height: 16px;
  object-fit: contain;
}

.detail-ranks {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.rank-chip {
  font-size: 11px;
  color: #fbbf24;
  background: rgba(251, 191, 36, 0.1);
  border: 1px solid rgba(251, 191, 36, 0.3);
  border-radius: 999px;
  padding: 1px 8px;
}

.detail-sections {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.detail-section {
  background: rgba(15, 23, 42, 0.5);
  border: 1px solid rgba(255, 255, 255, 0.05);
  border-radius: 10px;
  padding: 10px 12px;
}

.section-title {
  font-size: 12px;
  font-weight: 700;
  color: #fdba74;
  margin-bottom: 6px;
}

.section-para {
  margin: 0 0 6px;
  font-size: 12px;
  line-height: 1.7;
  color: #cbd5e1;
}

.section-para:last-child {
  margin-bottom: 0;
}

.para-label {
  color: #f8fafc;
}

.section-links {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 6px;
}

.section-link {
  font-size: 12px;
  color: #38bdf8;
  text-decoration: none;
}

.section-link:hover {
  text-decoration: underline;
}

.round-team {
  font-size: 13px;
  font-weight: 700;
  color: #e2e8f0;
}

.round-player {
  font-size: 12px;
  color: #cbd5e1;
}

.mock-block,
.news-block {
  margin-top: 16px;
}

.mock-source {
  font-size: 12px;
  color: #fb923c;
  text-decoration: none;
}

.mock-source:hover {
  text-decoration: underline;
}

.mock-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.mock-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(30, 41, 59, 0.7);
  border: 1px solid rgba(255, 255, 255, 0.06);
}

.mock-team {
  width: 44px;
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 700;
  color: #cbd5e1;
}

.mock-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.mock-player {
  font-size: 13px;
  font-weight: 700;
  color: #f8fafc;
}

.mock-meta {
  font-size: 11px;
  color: #94a3b8;
}

.mock-blurb {
  font-size: 11px;
  color: #64748b;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.news-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.news-count {
  font-size: 12px;
  color: #64748b;
}

.news-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.news-card {
  background: rgba(30, 41, 59, 0.75);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 14px;
  overflow: hidden;
  cursor: pointer;
  transition: transform 0.15s, border-color 0.15s;
}

.news-card:hover {
  transform: translateY(-3px);
  border-color: rgba(251, 146, 60, 0.45);
}

.news-img-box {
  height: 140px;
  background: rgba(15, 23, 42, 0.8);
}

.news-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.news-img-placeholder {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 34px;
}

.news-body {
  padding: 12px 14px 14px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.news-title {
  margin: 0;
  font-size: 14px;
  line-height: 1.45;
  color: #f1f5f9;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.news-desc {
  margin: 0;
  font-size: 12px;
  line-height: 1.5;
  color: #94a3b8;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.news-time {
  font-size: 11px;
  color: #64748b;
}

.prospect-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.prospect-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border-radius: 12px;
  background: rgba(30, 41, 59, 0.7);
  border: 1px solid rgba(255, 255, 255, 0.07);
}

.prospect-rank {
  width: 26px;
  font-weight: 800;
  color: #fb923c;
}

.prospect-avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 800;
  color: #fed7aa;
  background: radial-gradient(circle at 32% 28%, #7c2d12, #0f172a 76%);
  border: 1px solid rgba(251, 146, 60, 0.35);
}

.prospect-main {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.prospect-name {
  font-size: 14px;
  font-weight: 700;
  color: #f8fafc;
}

.prospect-meta {
  font-size: 12px;
  color: #94a3b8;
}

.team-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.team-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 12px;
  background: rgba(30, 41, 59, 0.7);
  border: 1px solid rgba(255, 255, 255, 0.07);
  cursor: pointer;
  transition: border-color 0.15s, transform 0.15s;
}

.team-card:hover {
  border-color: rgba(251, 146, 60, 0.45);
  transform: translateY(-2px);
}

.team-logo {
  width: 34px;
  height: 34px;
  object-fit: contain;
}

.team-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.team-name {
  font-size: 13px;
  font-weight: 700;
  color: #e2e8f0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.team-meta {
  font-size: 11px;
  color: #94a3b8;
}

.team-picks {
  font-size: 11px;
  color: #fb923c;
  border: 1px solid rgba(251, 146, 60, 0.35);
  border-radius: 999px;
  padding: 1px 8px;
  flex-shrink: 0;
}

@media (max-width: 900px) {
  .info-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .news-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .round-grid,
  .prospect-grid {
    grid-template-columns: 1fr;
  }
  .team-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .news-grid,
  .team-grid {
    grid-template-columns: 1fr;
  }
}
</style>