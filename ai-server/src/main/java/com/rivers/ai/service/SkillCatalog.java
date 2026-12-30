package com.rivers.ai.service;

import com.rivers.ai.SkillRes;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static java.util.Map.entry;

/**
 * 技能市场目录：与 NbaTools 中注册的工具一一对应，
 * 描述与示例问题用于前端技能卡片，TOOL_NAMES 用于按用户开关过滤注入模型的工具。
 */
@Component
public class SkillCatalog {

    private static final Map<String, List<String>> TOOL_NAMES = Map.ofEntries(
            entry("recent-games", List.of("getRecentGames", "getGamesByDay")),
            entry("game-calendar", List.of("getGameCalendar")),
            entry("game-detail", List.of("getGameDetail")),
            entry("team-standings", List.of("getTeamStandings")),
            entry("player-leaders", List.of("getPlayerStatLeaders")),
            entry("player-profile", List.of("searchPlayers", "getPlayerDetail")),
            entry("player-season-stats", List.of("getPlayerSeasonStats")),
            entry("compare-players", List.of("comparePlayers")),
            entry("team-overview", List.of("getTeamSeasonOverview")),
            entry("team-roster", List.of("getTeamRoster")),
            entry("team-schedule", List.of("getTeamSchedule")),
            entry("team-transactions", List.of("getTeamTransactions")),
            entry("news", List.of("getNews", "getNewsDetail")),
            entry("my-favorites", List.of("getMyFavorites"))
    );

    private static final List<SkillSpec> SKILLS = List.of(
            new SkillSpec("recent-games", "近期比赛", "比赛",
                    "查看今天或最近打完的比赛、比分与状态",
                    List.of("今天有哪些 NBA 比赛？", "最近打完的比赛结果如何？")),
            new SkillSpec("game-calendar", "比赛日历", "比赛",
                    "按月份查看每天的比赛场次，找比赛最密集的日子",
                    List.of("这个月哪些天比赛最多？", "12月每天有几场比赛？")),
            new SkillSpec("game-detail", "比赛详情", "比赛",
                    "单场比赛的每节比分与双方球员数据",
                    List.of("勇士上一场每节比分是多少？")),
            new SkillSpec("team-standings", "球队排名", "排名",
                    "东西部战绩排名、胜率、胜差与近期走势",
                    List.of("当前球队排名前十是谁？", "西部前八都有谁？")),
            new SkillSpec("player-leaders", "球员榜单", "排名",
                    "得分、篮板、助攻、抢断、盖帽等数据排行榜",
                    List.of("这个赛季得分榜前五是谁？", "场均助攻最多的球员是谁？")),
            new SkillSpec("player-profile", "球员资料", "球员",
                    "按姓名搜索球员，查球队、位置、身高体重、生日、大学等",
                    List.of("詹姆斯在哪支球队？身高多少？", "搜一下库里")),
            new SkillSpec("player-season-stats", "球员赛季数据", "球员",
                    "某球员本赛季场均数据、联盟对比与历年数据",
                    List.of("库里本赛季场均多少分？")),
            new SkillSpec("compare-players", "球员对比", "球员",
                    "两名球员数据并排对比，含联盟排名",
                    List.of("对比一下东契奇和亚历山大的数据")),
            new SkillSpec("team-overview", "球队赛季概况", "球队",
                    "球队场均数据、联盟排名与队内数据王",
                    List.of("湖人这赛季表现怎么样？")),
            new SkillSpec("team-roster", "球队阵容", "球队",
                    "球队当前阵容：位置、号码、身高体重与球龄",
                    List.of("勇士现在的阵容有哪些人？")),
            new SkillSpec("team-schedule", "球队赛程", "球队",
                    "某队最近打完或接下来的比赛安排",
                    List.of("凯尔特人最近几场比赛结果如何？", "湖人接下来打谁？")),
            new SkillSpec("team-transactions", "球队交易动态", "交易",
                    "球队最近的交易、签约与裁员流水",
                    List.of("湖人最近有什么交易或签约动态？")),
            new SkillSpec("news", "新闻速览", "新闻",
                    "最新 NBA 新闻列表与正文",
                    List.of("最近有什么 NBA 新闻？")),
            new SkillSpec("my-favorites", "我的关注", "个性化",
                    "已加入的球队社区、关注与粉丝情况（需登录）",
                    List.of("我关注了哪些球队社区？"))
    );

    private record SkillSpec(String key, String name, String category, String description,
                             List<String> examples) {
    }

    public List<SkillRes> skills() {
        return SKILLS.stream().map(this::toSkillRes).toList();
    }

    private SkillRes toSkillRes(SkillSpec spec) {
        return SkillRes.newBuilder()
                .setKey(spec.key())
                .setName(spec.name())
                .setCategory(spec.category())
                .setDescription(spec.description())
                .addAllExamples(spec.examples())
                .setEnabled(true)
                .build();
    }

    public boolean exists(String key) {
        return key != null && TOOL_NAMES.containsKey(key);
    }

    public Set<String> allToolNames() {
        return TOOL_NAMES.values().stream()
                .flatMap(List::stream)
                .collect(Collectors.toSet());
    }

    public Set<String> toolNamesOf(String key) {
        return new HashSet<>(TOOL_NAMES.getOrDefault(key, List.of()));
    }
}