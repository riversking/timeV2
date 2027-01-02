<template>
    <!-- 我的球队社区 -->
    <el-dialog
      v-model="visible"
      title="我的球队社区"
      width="460px"
      append-to-body
      destroy-on-close
      class="portal-user-dialog"
    >
      <div v-if="teams.length" class="user-list">
        <div v-for="t in teams" :key="t.teamId" class="user-row">
          <img v-if="logoOf(t)" :src="logoOf(t)" class="u-team-logo" alt="" @error="onImgError" />
          <div class="u-info">
            <b>{{ t.name }}</b>
            <span>{{ t.city }} · 已加入</span>
          </div>
          <el-button size="small" plain @click="goTeams">查看</el-button>
        </div>
      </div>
      <el-empty v-else description="还没有加入球队社区" :image-size="70" />
    </el-dialog>
</template>

<script setup lang="ts">
import type { PortalTeamSummary } from "@/types/portal/portalEntities";
const visible = defineModel<boolean>("visible", { required: true });

const props = defineProps<{
  teams: PortalTeamSummary[];
  logoOf: (team: PortalTeamSummary) => string;
  onImgError: (event: Event) => void;
  goTeams: () => void;
}>();
</script>

<style scoped src="./ProfileTeamsDialog.css"></style>
