package com.ruoyi.xmbj.controller;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.xmbj.domain.AfQuickNote;
import com.ruoyi.xmbj.service.IAfQuickNoteService;

/**
 * 快速笔记Controller
 *
 * 只读：笔记正文是 App 端编辑器生成的 data(jsonb)，后台造不出合法结构，
 * 因此不开放新增/修改/删除（早期生成器留下的写接口对着不存在的 id/content 列，调用必 500）。
 *
 * 注意：参数不用对象自动绑定，否则 uid=abc 会抛 NumberFormatException、
 * workspaceId=abc 会把 PG 的 cast 报错原文吐给前端。统一手工校验后给可读提示。
 *
 * @author 张继科
 * @date 2026-01-25
 */
@RestController
@RequestMapping("/xmbj/note")
public class AfQuickNoteController extends BaseController
{
    private static final Pattern UUID_RE = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private static final Pattern NUM_RE = Pattern.compile("^\\d{1,19}$");

    private static final Pattern DATE_RE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    /** 导出上限：快速笔记是 App 侧随手记，量大时全量导出会撑爆内存 */
    private static final int EXPORT_LIMIT = 5000;

    @Autowired
    private IAfQuickNoteService afQuickNoteService;

    /**
     * 查询快速笔记列表
     */
    @PreAuthorize("@ss.hasPermi('xmbj:note:list')")
    @GetMapping("/list")
    public TableDataInfo list(HttpServletRequest request)
    {
        startPage();
        List<AfQuickNote> list = afQuickNoteService.selectAfQuickNoteList(buildQuery(request));
        return getDataTable(list);
    }

    /**
     * 导出快速笔记列表
     */
    @PreAuthorize("@ss.hasPermi('xmbj:note:export')")
    @Log(title = "快速笔记", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, HttpServletRequest request)
    {
        AfQuickNote query = buildQuery(request);
        long total = afQuickNoteService.selectAfQuickNoteCount(query);
        if (total > EXPORT_LIMIT)
        {
            throw new ServiceException("符合条件的有 " + total + " 条，超过单次导出上限 "
                    + EXPORT_LIMIT + " 条，请先按用户 UID、空间或时间范围缩小后再导出");
        }
        List<AfQuickNote> list = afQuickNoteService.selectAfQuickNoteList(query);
        ExcelUtil<AfQuickNote> util = new ExcelUtil<AfQuickNote>(AfQuickNote.class);
        util.exportExcel(response, list, "快速笔记数据");
    }

    /**
     * 获取快速笔记详细信息
     */
    @PreAuthorize("@ss.hasPermi('xmbj:note:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") String id)
    {
        if (id == null || !UUID_RE.matcher(id).matches())
        {
            return AjaxResult.error("笔记标识不合法，请刷新页面后重试");
        }
        AfQuickNote note = afQuickNoteService.selectAfQuickNoteById(id);
        if (note == null)
        {
            return AjaxResult.error("笔记不存在或已被删除");
        }
        return success(note);
    }

    /**
     * 手工解析并校验筛选参数
     */
    private AfQuickNote buildQuery(HttpServletRequest request)
    {
        AfQuickNote query = new AfQuickNote();
        if (request == null)
        {
            return query;
        }
        Map<String, String> p = new java.util.HashMap<>();
        for (Map.Entry<String, String[]> e : request.getParameterMap().entrySet())
        {
            String[] v = e.getValue();
            p.put(e.getKey(), v == null || v.length == 0 ? null : v[0]);
        }
        String content = trim(p.get("content"));
        if (!content.isEmpty())
        {
            query.setContent(content);
        }
        String uid = trim(p.get("uid"));
        if (!uid.isEmpty())
        {
            if (!NUM_RE.matcher(uid).matches())
            {
                throw new ServiceException("用户 UID 只能是数字");
            }
            query.setUid(Long.valueOf(uid));
        }
        String workspaceId = trim(p.get("workspaceId"));
        if (!workspaceId.isEmpty())
        {
            if (!UUID_RE.matcher(workspaceId).matches())
            {
                throw new ServiceException("空间 ID 格式不正确，应为 36 位 uuid");
            }
            query.setWorkspaceId(workspaceId);
        }
        String beginTime = trim(p.get("params[beginTime]"));
        if (!beginTime.isEmpty())
        {
            if (!DATE_RE.matcher(beginTime).matches())
            {
                throw new ServiceException("开始日期格式不正确，应为 yyyy-MM-dd");
            }
            query.getParams().put("beginTime", beginTime);
        }
        String endTime = trim(p.get("params[endTime]"));
        if (!endTime.isEmpty())
        {
            if (!DATE_RE.matcher(endTime).matches())
            {
                throw new ServiceException("结束日期格式不正确，应为 yyyy-MM-dd");
            }
            query.getParams().put("endTime", endTime);
        }
        return query;
    }

    private static String trim(String s)
    {
        return s == null ? "" : s.trim();
    }
}
