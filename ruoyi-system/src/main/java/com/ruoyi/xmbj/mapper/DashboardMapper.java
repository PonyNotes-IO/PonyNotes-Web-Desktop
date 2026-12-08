package com.ruoyi.xmbj.mapper;

import java.util.List;
import java.util.Map;

import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;

/**
 * 首页概览统计（PG 从库：用户 / 会员 / 工作区 / 发布内容）。
 */
@DataSource(DataSourceType.SLAVE)
public interface DashboardMapper
{
    /**
     * 概览计数：用户、会员、工作区、发布内容与待处理项。
     */
    Map<String, Object> selectOverviewCounts();

    /**
     * 最近注册的用户（默认取 6 条），用于看板「最近注册」区块。
     */
    List<Map<String, Object>> selectRecentUsers();
}
