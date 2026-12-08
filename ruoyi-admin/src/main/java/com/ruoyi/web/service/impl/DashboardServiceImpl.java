package com.ruoyi.web.service.impl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.ruoyi.system.mapper.SysLogininforMapper;
import com.ruoyi.web.service.IDashboardService;
import com.ruoyi.xmbj.mapper.DashboardMapper;

/**
 * 首页概览：存量经营指标 + 后台登录活跃趋势 + 待办提醒。
 * 内容审核只作为待办清单中的一项，不作为首页主线。
 */
@Service
public class DashboardServiceImpl implements IDashboardService
{
    /** PG 从库：用户 / 会员 / 工作区 / 发布内容 */
    @Autowired
    private DashboardMapper dashboardMapper;

    /** 主库：后台登录日志 */
    @Autowired
    private SysLogininforMapper sysLogininforMapper;

    @Override
    public Map<String, Object> overview(int trendDays)
    {
        int days = trendDays <= 0 ? 14 : trendDays;

        Map<String, Object> counts = dashboardMapper.selectOverviewCounts();
        if (counts == null)
        {
            counts = new LinkedHashMap<>();
        }

        List<Map<String, Object>> trend = sysLogininforMapper.selectDailyLoginCount(days);
        long loginToday = lastValue(trend);

        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("usersTotal", num(counts, "users_total"));
        kpis.put("usersNew7d", num(counts, "users_new_7d"));
        kpis.put("membersActive", num(counts, "subs_active"));
        kpis.put("membersExpired", num(counts, "subs_expired"));
        kpis.put("workspaces", num(counts, "workspaces"));
        kpis.put("notesTotal", num(counts, "notes_total"));
        kpis.put("notesOnline", num(counts, "notes_online"));
        kpis.put("notesUnaudited", num(counts, "notes_unaudited"));
        kpis.put("subsExpiring7d", num(counts, "subs_expiring_7d"));
        kpis.put("loginToday", loginToday);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kpis", kpis);
        out.put("trend", trend == null ? new ArrayList<>() : trend);
        out.put("todos", buildTodos(counts, loginToday));
        out.put("recentUsers", dashboardMapper.selectRecentUsers());
        return out;
    }

    /**
     * 待办提醒：只列出确实有待处理项的条目，按紧急程度排序。
     */
    private List<Map<String, Object>> buildTodos(Map<String, Object> counts, long loginToday)
    {
        List<Map<String, Object>> todos = new ArrayList<>();

        long unaudited = num(counts, "notes_unaudited");
        if (unaudited > 0)
        {
            todos.add(todo(unaudited + " 条已发布内容尚未完成审核", "/doc/publishedNote", "warn", "去处理"));
        }

        long expiring = num(counts, "subs_expiring_7d");
        if (expiring > 0)
        {
            todos.add(todo(expiring + " 个会员订阅将在 7 天内到期", "/member/plans", "info", "去查看"));
        }

        long expired = num(counts, "subs_expired");
        if (expired > 0)
        {
            todos.add(todo(expired + " 个会员订阅已过期，建议确认续费情况", "/member/plans", "muted", "去核查"));
        }

        long rejected = num(counts, "notes_rejected_today");
        if (rejected > 0)
        {
            todos.add(todo(rejected + " 条内容今日因违规被下架，作者已收到通知", "/doc/publishedNote", "danger", "去查看"));
        }

        if (loginToday >= 30)
        {
            todos.add(todo("今日后台登录 " + loginToday + " 次，建议抽查访问记录", "/sys/log/logininfor", "muted", "去查看"));
        }

        if (todos.isEmpty())
        {
            todos.add(todo("当前没有待处理事项", "", "ok", ""));
        }
        return todos;
    }

    private Map<String, Object> todo(String text, String link, String level, String action)
    {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("text", text);
        m.put("link", link);
        m.put("level", level);
        m.put("action", action);
        return m;
    }

    private long lastValue(List<Map<String, Object>> trend)
    {
        if (trend == null || trend.isEmpty())
        {
            return 0L;
        }
        Map<String, Object> last = trend.get(trend.size() - 1);
        Object v = last.get("value");
        if (v == null)
        {
            v = last.get("VALUE");
        }
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }

    private long num(Map<String, Object> map, String key)
    {
        Object v = map.get(key);
        if (v == null)
        {
            v = map.get(key.toUpperCase());
        }
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }
}
