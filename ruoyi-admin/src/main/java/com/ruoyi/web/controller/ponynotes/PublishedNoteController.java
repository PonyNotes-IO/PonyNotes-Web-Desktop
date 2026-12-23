package com.ruoyi.web.controller.ponynotes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.web.service.IPublishedNoteService;
import com.ruoyi.xmbj.domain.PublishedNote;

/**
 * 发布笔记管理：内容审核、违规下架、通知作者。
 */
@RestController
@RequestMapping("/xmbj/publishedNote")
public class PublishedNoteController extends BaseController
{
    @Autowired
    private IPublishedNoteService publishedNoteService;

    /** workspaceId / viewId 都是 uuid 列，格式不对会在 SQL 层抛 PSQLException 并把整段 SQL 吐给前端 */
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    /**
     * @return 校验不通过时的提示，通过返回 null
     */
    private String checkIds(String workspaceId, String viewId)
    {
        if (StringUtils.isEmpty(workspaceId) || StringUtils.isEmpty(viewId))
        {
            return "缺少 workspaceId 或 viewId";
        }
        if (!UUID_PATTERN.matcher(workspaceId).matches() || !UUID_PATTERN.matcher(viewId).matches())
        {
            return "workspaceId / viewId 格式不正确";
        }
        return null;
    }

    /**
     * 审核总览：KPI 计数 + 近 14 天审核量趋势（看板与列表页共用）。
     */
    @PreAuthorize("@ss.hasPermi('xmbj:publishedNote:list')")
    @GetMapping("/overview")
    public AjaxResult overview(@RequestParam(value = "days", required = false, defaultValue = "14") int days)
    {
        return AjaxResult.success(publishedNoteService.overview(days));
    }

    /**
     * 发布笔记列表（含审核状态）。
     */
    @PreAuthorize("@ss.hasPermi('xmbj:publishedNote:list')")
    @GetMapping("/list")
    public TableDataInfo list(PublishedNote query)
    {
        startPage();
        List<PublishedNote> list = publishedNoteService.selectPublishedNoteList(query);
        return getDataTable(list);
    }

    /**
     * 详情包含仅供复核的发布快照，不缓存下架资源地址。
     */
    @PreAuthorize("@ss.hasPermi('xmbj:publishedNote:list')")
    @GetMapping("/detail")
    public AjaxResult detail(@RequestParam(required = false) String workspaceId,
                            @RequestParam(required = false) String viewId,
                            javax.servlet.http.HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
        String err = checkIds(workspaceId, viewId);
        if (err != null)
        {
            return AjaxResult.error(err);
        }
        return AjaxResult.success(publishedNoteService.selectPublishedNoteDetail(workspaceId, viewId));
    }

    /**
     * 审核单条。
     * body: { workspaceId, viewId, autoHandle }
     */
    @PreAuthorize("@ss.hasPermi('xmbj:publishedNote:audit')")
    @Log(title = "发布笔记审核", businessType = BusinessType.UPDATE)
    @PostMapping("/audit")
    public AjaxResult audit(@RequestBody JSONObject body)
    {
        String workspaceId = body.getString("workspaceId");
        String viewId = body.getString("viewId");
        boolean autoHandle = !Boolean.FALSE.equals(body.getBoolean("autoHandle"));
        String err = checkIds(workspaceId, viewId);
        if (err != null)
        {
            return AjaxResult.error(err);
        }
        return AjaxResult.success(publishedNoteService.auditOne(workspaceId, viewId, autoHandle, SecurityUtils.getUsername()));
    }

    /**
     * 批量审核。
     * body: { items: [{workspaceId, viewId}], autoHandle }
     */
    @PreAuthorize("@ss.hasPermi('xmbj:publishedNote:audit')")
    @Log(title = "发布笔记批量审核", businessType = BusinessType.UPDATE)
    @PostMapping("/auditBatch")
    public AjaxResult auditBatch(@RequestBody JSONObject body)
    {
        JSONArray items = body.getJSONArray("items");
        if (items == null || items.isEmpty())
        {
            return AjaxResult.error("请选择需要审核的笔记");
        }
        boolean autoHandle = !Boolean.FALSE.equals(body.getBoolean("autoHandle"));
        String operator = SecurityUtils.getUsername();

        int total = 0;
        int passed = 0;
        int pending = 0;
        int rejected = 0;
        int review = 0;
        int failed = 0;
        List<Map<String, Object>> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++)
        {
            JSONObject item = items.getJSONObject(i);
            String workspaceId = item.getString("workspaceId");
            String viewId = item.getString("viewId");
            total++;
            String badId = checkIds(workspaceId, viewId);
            if (badId != null)
            {
                failed++;
                Map<String, Object> f = new LinkedHashMap<>();
                f.put("viewId", viewId);
                f.put("message", badId);
                failures.add(f);
                continue;
            }
            try
            {
                PublishedNote result = publishedNoteService.auditOne(workspaceId, viewId, autoHandle, operator);
                String status = result.getAuditStatus();
                if ("pending".equals(status))
                {
                    pending++;
                }
                else if ("pass".equals(status))
                {
                    passed++;
                }
                else if ("reject".equals(status))
                {
                    rejected++;
                }
                else
                {
                    review++;
                }
            }
            catch (Exception e)
            {
                failed++;
                Map<String, Object> f = new LinkedHashMap<>();
                f.put("viewId", viewId);
                f.put("message", e.getMessage());
                failures.add(f);
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("passed", passed);
        data.put("pending", pending);
        data.put("rejected", rejected);
        data.put("review", review);
        data.put("failed", failed);
        data.put("failures", failures);
        return AjaxResult.success(data);
    }

    /**
     * 人工下架并通知作者。
     * body: { workspaceId, viewId, reason }
     */
    @PreAuthorize("@ss.hasPermi('xmbj:publishedNote:offline')")
    @Log(title = "发布笔记下架", businessType = BusinessType.UPDATE)
    @PostMapping("/offline")
    public AjaxResult offline(@RequestBody JSONObject body)
    {
        String workspaceId = body.getString("workspaceId");
        String viewId = body.getString("viewId");
        String err = checkIds(workspaceId, viewId);
        if (err != null)
        {
            return AjaxResult.error(err);
        }
        int rows = publishedNoteService.offline(workspaceId, viewId, body.getString("reason"), SecurityUtils.getUsername());
        return rows > 0 ? AjaxResult.success("已下架并通知作者") : AjaxResult.error("该笔记当前不是已发布状态");
    }

    /**
     * 恢复上架。
     */
    @PreAuthorize("@ss.hasPermi('xmbj:publishedNote:restore')")
    @Log(title = "发布笔记恢复", businessType = BusinessType.UPDATE)
    @PostMapping("/restore")
    public AjaxResult restore(@RequestBody JSONObject body)
    {
        String workspaceId = body.getString("workspaceId");
        String viewId = body.getString("viewId");
        String err = checkIds(workspaceId, viewId);
        if (err != null)
        {
            return AjaxResult.error(err);
        }
        int rows = publishedNoteService.restore(workspaceId, viewId, SecurityUtils.getUsername());
        return rows > 0 ? AjaxResult.success("已恢复上架") : AjaxResult.error("该笔记当前已是上架状态");
    }
}
