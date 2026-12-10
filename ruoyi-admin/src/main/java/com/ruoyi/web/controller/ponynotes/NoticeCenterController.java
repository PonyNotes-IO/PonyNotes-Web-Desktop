package com.ruoyi.web.controller.ponynotes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.mapper.NoticeCenterMapper;

/**
 * 系统通知（对齐后台原型 #/notices）。
 *
 * 数据落在 RuoYi 原生 sys_notice（MySQL 主库），在原有 title/content 之上扩展了
 * 类型、展示位置、推送对象、发布状态、阅读率、发布时间，从而支持原型的
 * 「草稿 → 发布 → 下线」流程。
 *
 * 发布语义：publish_state = published 后由 APP 端消息中心按 target 拉取；
 * 阅读率由 APP 端回填 read_rate，未回填时后台显示「—」，不编造数据。
 */
@RestController
@RequestMapping("/xmbj/notice")
public class NoticeCenterController extends BaseController
{
    @Autowired
    private NoticeCenterMapper noticeCenterMapper;

    @PreAuthorize("@ss.hasPermi('system:notice:query')")
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
                              @RequestParam(required = false) String state,
                              @RequestParam(required = false) String kind)
    {
        startPage();
        List<Map<String, Object>> rows = noticeCenterMapper.selectNoticeList(keyword, state, kind);
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('system:notice:query')")
    @GetMapping("/stats")
    public AjaxResult stats(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String state,
                            @RequestParam(required = false) String kind)
    {
        return AjaxResult.success(noticeCenterMapper.selectNoticeStats(keyword, state, kind));
    }

    @PreAuthorize("@ss.hasPermi('system:notice:query')")
    @GetMapping("/{noticeId}")
    public AjaxResult detail(@PathVariable Long noticeId)
    {
        Map<String, Object> row = noticeCenterMapper.selectNoticeById(noticeId);
        return row == null ? AjaxResult.error("通知不存在或已被删除") : AjaxResult.success(row);
    }

    /**
     * 新建：state 传 published 表示「保存并发布」，传 draft 表示「存草稿」。
     * 编辑走 /update，两个入口分开是为了让操作日志能区分「新增」和「修改」。
     */
    @Log(title = "系统通知", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('system:notice:add')")
    @PostMapping("/save")
    public AjaxResult save(@RequestBody Map<String, Object> body)
    {
        return doSave(body, false);
    }

    @Log(title = "系统通知", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('system:notice:edit')")
    @PostMapping("/update")
    public AjaxResult update(@RequestBody Map<String, Object> body)
    {
        return doSave(body, true);
    }

    private AjaxResult doSave(Map<String, Object> body, boolean updating)
    {
        String title = trim(body.get("title"));
        String content = trim(body.get("content"));
        if (StringUtils.isEmpty(title))
        {
            return AjaxResult.error("请填写通知标题");
        }
        if (title.length() > 50)
        {
            return AjaxResult.error("通知标题不能超过 50 个字");
        }
        if (StringUtils.isEmpty(content))
        {
            return AjaxResult.error("请填写通知正文");
        }
        String state = trim(body.get("state"));
        if (!"published".equals(state) && !"offline".equals(state))
        {
            state = "draft";
        }
        String summary = trim(body.get("summary"));
        if (StringUtils.isEmpty(summary))
        {
            summary = plainText(content);
            if (summary.length() > 120)
            {
                summary = summary.substring(0, 120);
            }
        }
        Map<String, Object> notice = new LinkedHashMap<>();
        notice.put("title", title);
        notice.put("content", content);
        notice.put("summary", summary);
        // notice_type 保留 RuoYi 原生口径：1 通知 / 2 公告。这里统一按「通知」存，类型由 notice_kind 表达。
        notice.put("noticeType", "1");
        notice.put("kind", orDefault(trim(body.get("kind")), "system"));
        // 展示位置（position）已从后台界面整体移除：APP 端消息通道尚未接入，配了也不生效，
        // 留着只会让人误以为能控制投放位置。表字段是 NOT NULL，这里固定写默认值占位，
        // 等客户端真的接入消息中心后，再把表单和这个取值一起恢复。
        notice.put("position", orDefault(trim(body.get("position")), "popup_msg"));
        notice.put("target", orDefault(trim(body.get("target")), "all"));
        notice.put("state", state);
        notice.put("createBy", SecurityUtils.getUsername());
        notice.put("updateBy", SecurityUtils.getUsername());

        Long noticeId = toLong(body.get("noticeId"));
        if (updating)
        {
            if (noticeId == null)
            {
                return AjaxResult.error("缺少要修改的通知");
            }
            notice.put("noticeId", noticeId);
            int rows = noticeCenterMapper.updateNotice(notice);
            return rows > 0 ? AjaxResult.success("已保存") : AjaxResult.error("通知不存在或已被删除");
        }
        noticeCenterMapper.insertNotice(notice);
        return AjaxResult.success("已创建", notice.get("noticeId"));
    }

    @Log(title = "系统通知", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('system:notice:edit')")
    @PostMapping("/publish/{noticeId}")
    public AjaxResult publish(@PathVariable Long noticeId)
    {
        int rows = noticeCenterMapper.publishNotice(noticeId);
        return rows > 0 ? AjaxResult.success("已发布，APP 端下次拉取时生效") : AjaxResult.error("通知不存在或已被删除");
    }

    @Log(title = "系统通知", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('system:notice:edit')")
    @PostMapping("/offline/{noticeId}")
    public AjaxResult offline(@PathVariable Long noticeId)
    {
        int rows = noticeCenterMapper.offlineNotice(noticeId);
        return rows > 0 ? AjaxResult.success("已下线") : AjaxResult.error("通知不存在或已被删除");
    }

    @Log(title = "系统通知", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('system:notice:remove')")
    @DeleteMapping("/{noticeId}")
    public AjaxResult remove(@PathVariable Long noticeId)
    {
        return noticeCenterMapper.deleteNotice(noticeId) > 0 ? AjaxResult.success("已删除") : AjaxResult.error("通知不存在或已被删除");
    }

    /* ------------------------------ 工具 ------------------------------ */

    private static String trim(Object value)
    {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String orDefault(String value, String fallback)
    {
        return StringUtils.isEmpty(value) ? fallback : value;
    }

    private static Long toLong(Object value)
    {
        if (value == null || StringUtils.isEmpty(String.valueOf(value)))
        {
            return null;
        }
        try
        {
            return Long.valueOf(String.valueOf(value).trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    /** 正文去标签取纯文本，用于「摘要」兜底与列表预览 */
    private static String plainText(String html)
    {
        if (html == null)
        {
            return "";
        }
        return html.replaceAll("<[^>]+>", " ")
                   .replaceAll("&nbsp;", " ")
                   .replaceAll("\\s+", " ")
                   .trim();
    }
}
