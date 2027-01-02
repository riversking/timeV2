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
            <article
              v-for="item in news"
              :key="item.id"
              class="news-card"
              role="button"
              tabindex="0"
              @click="openNews(item)"
              @keydown.enter.prevent="openNews(item)"
              @keydown.space.prevent="openNews(item)"
            >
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
            aria-label="选秀届次"
            size="small"
            class="season-select"
            placeholder="选择届次"
            @change="onSeasonChange"
          >
            <el-option
              v-for="item in seasons"
              :key="item.season"
              :label="`${item.season} 届`"
              :value="item.season ?? 0"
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
            <div
              class="round-item"
              :class="{ clickable: !!pick.athleteId }"
              :role="pick.athleteId ? 'button' : undefined"
              :tabindex="pick.athleteId ? 0 : undefined"
              @click="togglePick(pick)"
              @keydown.enter.prevent="togglePick(pick)"
              @keydown.space.prevent="togglePick(pick)"
            >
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
                          v-for="link in section.links.filter((item) => safeHttpUrl(item.url))"
                          :key="link.url"
                          :href="safeHttpUrl(link.url)"
                          target="_blank"
                          rel="noopener noreferrer"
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
          <div
            v-for="team in teams"
            :key="team.id"
            class="team-card"
            role="button"
            tabindex="0"
            @click="openTeam(team)"
            @keydown.enter.prevent="openTeam(team)"
            @keydown.space.prevent="openTeam(team)"
          >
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
import NewsDetailDialog from "@/components/portal/NewsDetailDialog.vue";
import { safeHttpUrl } from "@/utils/url";
import type { DraftAthleteDetail, DraftMetadata, DraftNews, DraftPageData, DraftPick, DraftPreviewSource, DraftProspect, DraftRound, DraftSeasonItem, DraftTeam, MockPick } from "@/types/portal/portalEntities";
import type { NewsItem } from "@/types/portal/portalEntities";

const router = useRouter();

const tabs = [
  { key: "draftcast", label: "选秀前瞻" },
  { key: "rounds", label: "轮次" },
  { key: "best", label: "待选新秀" },
  { key: "teams", label: "球队" },
];

const loading = ref(false);
const page = ref<DraftPageData | null>(null);
const activeTab = ref("draftcast");
const activeRound = ref(1);
const seasons = ref<DraftSeasonItem[]>([]);
const selectedSeason = ref<number | null>(null);
const newsVisible = ref(false);
const currentNews = ref<NewsItem | null>(null);

const meta = computed<DraftMetadata>(() => page.value?.meta || {});
const rounds = computed<DraftRound[]>(() => page.value?.rounds?.rounds || []);
const teams = computed<DraftTeam[]>(() => page.value?.teams?.teams || []);
const prospects = computed<DraftProspect[]>(() => page.value?.prospects?.prospects || []);
const news = computed<DraftNews[]>(() => page.value?.news?.news || []);

const previewSource = computed<DraftPreviewSource | null>(() => page.value?.preview?.source || null);

const mockPicks = computed<MockPick[]>(() => page.value?.preview?.picks || []);


const activePicks = computed<DraftPick[]>(() => {
  const round = rounds.value.find((r) => Number(r.number) === activeRound.value);
  return round?.picks || [];
});

const expandedOverall = ref<number | null>(null);
const loadingKey = ref<string | null>(null);
const athleteCache = reactive<Record<string, DraftAthleteDetail>>({});
const errorMap = reactive<Record<string, string>>({});

const activePick = computed<DraftPick | null>(
  () => activePicks.value.find((p) => p.overall === expandedOverall.value) || null,
);
const activeKey = computed(() =>
  activePick.value?.athleteId ? `${selectedSeason.value}-${activePick.value.athleteId}` : "",
);
const activeDetail = computed<DraftAthleteDetail | null>(() => (activeKey.value ? athleteCache[activeKey.value] || null : null));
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
    athleteCache[key] = res.data as DraftAthleteDetail;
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

const roundLabel = (round: DraftRound) =>
  Number(round.number) === 1 ? "第 1 轮" : Number(round.number) === 2 ? "第 2 轮" : `第 ${round.number} 轮`;

const loadSeasons = async () => {
  try {
    const res = await getDraftSeasons();
    if (res.code === 200) {
      seasons.value = (res.data?.seasons || []) as DraftSeasonItem[];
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
    page.value = (res.data || null) as DraftPageData | null;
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

const formatNewsTime = (raw?: string) => {
  if (!raw) return "";
  if (!raw) return "";
  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) return raw;
  return date.toLocaleString("zh-CN", { hour12: false });
};

const openNews = (item: DraftNews) => {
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

const openTeam = (team: DraftTeam) => {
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

<style scoped src="./PortalDraft.css"></style>
<style>
.news-card:focus-visible,
.round-item.clickable:focus-visible,
.team-card:focus-visible {
  outline: 2px solid var(--portal-brand);
  outline-offset: 2px;
}
</style>
