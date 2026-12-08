package com.ruoyi.web.service;

import java.util.Map;

/**
 * 首页概览服务：聚合经营指标、活跃趋势与待办提醒。
 */
public interface IDashboardService
{
    /**
     * 首页概览数据。
     *
     * @param trendDays 趋势天数
     * @return kpis / trend / todos
     */
    Map<String, Object> overview(int trendDays);
}
