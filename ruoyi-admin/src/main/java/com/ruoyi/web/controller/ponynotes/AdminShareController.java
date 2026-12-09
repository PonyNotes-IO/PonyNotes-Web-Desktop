package com.ruoyi.web.controller.ponynotes;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.xmbj.mapper.AdminShareMapper;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 文档模块（对齐后台原型 #/shares、#/revokelog）。
 *
 * 两页共用 af_published_collab：
 *   共享链接 —— 全量；unpublished_at 为空即「生效中」；
 *   撤回记录 —— 只取 unpublished_at 非空的行。撤回动作本身就是写这个字段，
 *               所以撤完立刻出现在撤回记录里，无需额外日志表。
 *
 * 测试库缺 分享范围 / 有效期 / 访问次数 / 撤回原因 的字段，这些列如实返回空，
 * 前端显示「未记录」。文档正文是 Yjs 二进制（blob），后台不解码，只提供原文件下载。
 *
 * 撤回人：表里没有 revoker 字段，且直接加列会让 Go 端 StructScan 报错，
 * 因此后台撤回时把操作人写进 metadata.adminRevoke（jsonb 合并，不动其它键）；
 * App 端用户自助撤回没有该键，撤回记录页如实显示「用户自助撤回」。
 */
@RestController
@RequestMapping("/xmbj/share")
public class AdminShareController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(AdminShareController.class);

    /** 与前端 uuid 主键一致；非法值直接拦住，避免 PG 把 SQL 原文吐给浏览器 */
    private static final Pattern UUID_RE = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private static final Pattern NUM_RE = Pattern.compile("^\\d{1,19}$");

    private static final int NAME_MAX = 80;

    @Autowired
    private AdminShareMapper adminShareMapper;

    /* ------------------------------ 共享链接 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('xmbj:share:list')")
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
                              @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminShareMapper.selectShareList(keyword, status);
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('xmbj:share:list')")
    @GetMapping("/stats")
    public AjaxResult stats(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminShareMapper.selectShareStats(keyword, status));
    }

    /** 查看内容：返回元信息，不含正文（正文是 Yjs 二进制） */
    @PreAuthorize("@ss.hasPermi('xmbj:share:list')")
    @GetMapping("/detail")
    public AjaxResult detail(@RequestParam(required = false) String workspaceId,
                             @RequestParam(required = false) String viewId)
    {
        String bad = checkIds(workspaceId, viewId);
        if (bad != null)
        {
            return AjaxResult.error(bad);
        }
        Map<String, Object> row = adminShareMapper.selectShareDetail(workspaceId, viewId);
        return row == null ? AjaxResult.error("分享记录不存在或已被删除") : AjaxResult.success(row);
    }

    /** 下载分享内容原文（Yjs 二进制，原样导出）。GET 便于直接打开，POST 供前端 download 工具复用 */
    @PreAuthorize("@ss.hasPermi('xmbj:share:list')")
    @RequestMapping(value = "/content", method = { RequestMethod.GET, RequestMethod.POST })
    public void content(@RequestParam(required = false) String workspaceId,
                        @RequestParam(required = false) String viewId,
                        HttpServletResponse response) throws IOException
    {
        // 下载接口不能走 AjaxResult：浏览器会把错误 JSON 当 .bin 存下来。
        // 这里自己判错，返回 4xx + 纯文本，前端 download 工具会弹出失败提示。
        String bad = checkIds(workspaceId, viewId);
        if (bad != null)
        {
            writePlain(response, 400, bad);
            return;
        }
        Map<String, Object> row = adminShareMapper.selectShareDetail(workspaceId, viewId);
        if (row == null)
        {
            writePlain(response, 404, "分享记录不存在或已被删除");
            return;
        }
        String base64 = adminShareMapper.selectShareContent(workspaceId, viewId);
        // MimeDecoder 容忍换行等空白字符，与 SQL 端的 replace 形成双保险
        byte[] data = (base64 == null || base64.isEmpty())
                ? new byte[0]
                : Base64.getMimeDecoder().decode(base64);

        String name = String.valueOf(row.getOrDefault("publishName", "share"));
        String fileName = URLEncoder.encode(name + ".bin", StandardCharsets.UTF_8.name())
                .replaceAll("\\+", "%20");

        response.reset();
        response.setContentType("application/octet-stream");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + fileName);
        response.setContentLength(data.length);
        response.getOutputStream().write(data);
        response.getOutputStream().flush();
    }

    /** 撤回单条：链接立即失效，记录保留 */
    @PreAuthorize("@ss.hasPermi('xmbj:share:revoke')")
    @Log(title = "共享链接撤回", businessType = BusinessType.UPDATE)
    @PostMapping("/revoke")
    public AjaxResult revoke(@RequestParam(required = false) String workspaceId,
                             @RequestParam(required = false) String viewId)
    {
        // 撤回是写操作，被拒绝时抛 ServiceException 而不是返回 AjaxResult.error：
        // 后者会被操作日志记成「正常」，事后审计看不出这次撤回到底成没成。
        String bad = checkIds(workspaceId, viewId);
        if (bad != null)
        {
            throw new ServiceException(bad);
        }
        Map<String, Object> row = adminShareMapper.selectShareDetail(workspaceId, viewId);
        if (row == null)
        {
            throw new ServiceException("分享记录不存在或已被删除");
        }
        String operatorName = currentOperatorName();
        int rows = adminShareMapper.revokeShare(workspaceId, viewId,
                SecurityUtils.getUserId(), operatorName);
        if (rows <= 0)
        {
            throw new ServiceException("该分享已是撤回状态，无需重复撤回");
        }
        notifyRevoked(workspaceId, viewId, String.valueOf(row.get("publishName")),
                row.get("publishedBy"), operatorName);
        return AjaxResult.success("已撤回，链接立即失效");
    }

    /** 批量撤回 */
    @PreAuthorize("@ss.hasPermi('xmbj:share:revoke')")
    @Log(title = "共享链接批量撤回", businessType = BusinessType.UPDATE)
    @PostMapping("/batchRevoke")
    public AjaxResult batchRevoke(@RequestBody(required = false) List<Map<String, String>> items)
    {
        if (items == null || items.isEmpty())
        {
            throw new ServiceException("请先选择要撤回的分享");
        }
        // 逐条校验：非法 uuid 混在批次里会让整条 SQL 失败、且吐 PG 原文
        List<Map<String, String>> valid = new ArrayList<>();
        int invalid = 0;
        for (Map<String, String> it : items)
        {
            String wid = it == null ? null : it.get("workspaceId");
            String vid = it == null ? null : it.get("viewId");
            if (checkIds(wid, vid) != null)
            {
                invalid++;
                continue;
            }
            Map<String, String> one = new LinkedHashMap<>();
            one.put("workspaceId", wid);
            one.put("viewId", vid);
            valid.add(one);
        }
        if (valid.isEmpty())
        {
            throw new ServiceException("选中的分享参数不合法，请刷新页面后重试");
        }
        String operatorName = currentOperatorName();
        int rows = adminShareMapper.batchRevokeShare(valid, SecurityUtils.getUserId(), operatorName);
        if (rows <= 0)
        {
            throw new ServiceException("选中的分享均已撤回，无需重复操作");
        }

        // 只给真正被撤回的那几条发通知
        for (Map<String, String> one : valid)
        {
            Map<String, Object> row = adminShareMapper.selectShareDetail(
                    one.get("workspaceId"), one.get("viewId"));
            if (row != null && "revoked".equals(row.get("status")))
            {
                notifyRevoked(one.get("workspaceId"), one.get("viewId"),
                        String.valueOf(row.get("publishName")), row.get("publishedBy"), operatorName);
            }
        }
        String msg = "已撤回 " + rows + " 条分享";
        if (invalid > 0)
        {
            msg += "，另有 " + invalid + " 条参数不合法已跳过";
        }
        return AjaxResult.success(msg);
    }

    /** 新建分享 */
    @PreAuthorize("@ss.hasPermi('xmbj:share:list')")
    @Log(title = "共享链接新建", businessType = BusinessType.INSERT)
    @PostMapping("/create")
    public AjaxResult create(@RequestParam(required = false) String workspaceId,
                             @RequestParam(required = false) String publishName,
                             @RequestParam(required = false) String publishedBy)
    {
        String name = publishName == null ? "" : publishName.trim();
        if (name.isEmpty())
        {
            throw new ServiceException("请填写文档名称");
        }
        if (name.length() > NAME_MAX)
        {
            throw new ServiceException("文档名称不能超过 " + NAME_MAX + " 个字符");
        }
        if (workspaceId == null || !UUID_RE.matcher(workspaceId).matches())
        {
            throw new ServiceException("请选择有效的工作区");
        }
        if (publishedBy == null || !NUM_RE.matcher(publishedBy).matches())
        {
            throw new ServiceException("请选择有效的分享人");
        }
        try
        {
            String viewId = adminShareMapper.createShare(workspaceId, name, Long.valueOf(publishedBy));
            AjaxResult ok = AjaxResult.success("分享已创建，链接已生成");
            ok.put("viewId", viewId);
            ok.put("linkNo", "/s/" + (viewId == null ? "" : viewId.substring(0, Math.min(6, viewId.length()))));
            return ok;
        }
        catch (DuplicateKeyException e)
        {
            throw new ServiceException("该工作区下已存在同名分享：" + name + "（如需重新分享请换个名称）");
        }
        catch (DataIntegrityViolationException e)
        {
            // 外键失败有两种：工作区被删 / 用户被删，按当前库情况给可读提示
            throw new ServiceException("创建失败：所选工作区或分享人已不存在，请刷新下拉选项后重试");
        }
    }

    /* ------------------------------ 撤回记录 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('xmbj:share:revoke')")
    @GetMapping("/revocations")
    public TableDataInfo revocations()
    {
        startPage();
        List<Map<String, Object>> rows = adminShareMapper.selectRevocationList();
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('xmbj:share:revoke')")
    @GetMapping("/revokeStats")
    public AjaxResult revokeStats()
    {
        return AjaxResult.success(adminShareMapper.selectRevokeStats());
    }

    /* ------------------------------ 下拉选项 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('xmbj:share:list')")
    @GetMapping("/options")
    public AjaxResult options()
    {
        AjaxResult ajax = AjaxResult.success();
        ajax.put("workspaces", adminShareMapper.selectWorkspaceOptions());
        ajax.put("users", adminShareMapper.selectUserOptions());
        return ajax;
    }

    /* ------------------------------ 内部方法 ------------------------------ */

    /** 两个 uuid 都合法返回 null，否则返回给用户看的提示 */
    private String checkIds(String workspaceId, String viewId)
    {
        if (workspaceId == null || workspaceId.trim().isEmpty()
                || viewId == null || viewId.trim().isEmpty())
        {
            return "请选择要操作的分享记录";
        }
        if (!UUID_RE.matcher(workspaceId).matches() || !UUID_RE.matcher(viewId).matches())
        {
            return "分享记录标识不合法，请刷新页面后重试";
        }
        return null;
    }

    private String currentOperatorName()
    {
        try
        {
            String nick = SecurityUtils.getLoginUser().getUser().getNickName();
            if (nick != null && !nick.trim().isEmpty())
            {
                return nick.trim();
            }
            return SecurityUtils.getUsername();
        }
        catch (Exception e)
        {
            return "后台管理员";
        }
    }

    /** 后台替用户撤回后留一条站内信，避免用户以为链接莫名失效 */
    private void notifyRevoked(String workspaceId, String viewId, String publishName,
                               Object recipient, String operatorName)
    {
        if (recipient == null)
        {
            return;
        }
        long uid;
        try
        {
            uid = Long.parseLong(String.valueOf(recipient));
        }
        catch (NumberFormatException e)
        {
            return;
        }
        try
        {
            String payload = "{\"title\":\"分享已撤回\",\"content\":\"《" + escapeJson(publishName)
                    + "》的共享链接已被管理员撤回，链接立即失效。\",\"workspaceId\":\"" + workspaceId
                    + "\",\"viewId\":\"" + viewId + "\",\"operator\":\"" + escapeJson(operatorName) + "\"}";
            adminShareMapper.insertNotification(workspaceId, "share_revoked", payload, uid);
        }
        catch (Exception e)
        {
            // 通知失败不影响撤回结果，但要留日志，避免像之前那样静默丢消息
            log.warn("撤回站内信写入失败 viewId={} uid={} : {}", viewId, uid, e.getMessage());
        }
    }

    private static String escapeJson(String s)
    {
        if (s == null)
        {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }

    private static void writePlain(HttpServletResponse response, int status, String msg) throws IOException
    {
        response.reset();
        response.setStatus(status);
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().write(msg);
        response.getWriter().flush();
    }
}
