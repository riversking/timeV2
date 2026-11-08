package com.rivers.nba.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 比赛详情缓存（每节比分 + 双方球员数据，由定时任务从 ESPN 同步）
 *
 * @author rivers
 * @since 2026-11-06
 */
@Data
@Table("game_detail")
public class GameDetailEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    private Long id;

    private Integer gameId;

    /**
     * 详情 JSON：{periods, awayBox, homeBox}
     */
    private String detailJson;

    /**
     * 是否已抓取完场最终数据：0-否（下轮继续刷新），1-是
     */
    private Integer isFinal;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
