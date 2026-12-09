package com.ruoyi.web.controller.ponynotes;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.web.service.IDashboardService;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 首页数据看板：经营概览 + 活跃趋势 + 待办提醒。
 */
@RestController
@RequestMapping("/xmbj/dashboard")
public class DashboardController extends BaseController
{
    @Autowired
    private IDashboardService dashboardService;

    /**
     * 概览数据。
     *
     * @param days 趋势天数，默认 14
     */
    @PreAuthorize("@ss.hasPermi('xmbj:dashboard:view')")
    @GetMapping("/overview")
    public AjaxResult overview(@RequestParam(value = "days", required = false, defaultValue = "14") int days)
    {
        return AjaxResult.success(dashboardService.overview(days));
    }
}
