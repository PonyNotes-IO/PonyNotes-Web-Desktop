package com.ruoyi.web.controller.ponynotes;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.xmbj.mapper.AdminShareMapper;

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
 */
@RestController
@RequestMapping("/xmbj/share")
public class AdminShareController extends BaseController
{
    @Autowired
    private AdminShareMapper adminShareMapper;

    /* ------------------------------ 共享链接 ------------------------------ */

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
                              @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminShareMapper.selectShareList(keyword, status);
        return getDataTable(rows);
    }

    @GetMapping("/stats")
    public AjaxResult stats(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminShareMapper.selectShareStats(keyword, status));
    }

    /** 查看内容：返回元信息，不含正文（正文是 Yjs 二进制） */
    @GetMapping("/detail")
    public AjaxResult detail(@RequestParam String workspaceId, @RequestParam String viewId)
    {
        Map<String, Object> row = adminShareMapper.selectShareDetail(workspaceId, viewId);
        return row == null ? AjaxResult.error("分享记录不存在") : AjaxResult.success(row);
    }

    /** 下载分享内容原文（Yjs 二进制，原样导出）。GET 便于直接打开，POST 供前端 download 工具复用 */
    @RequestMapping(value = "/content", method = { RequestMethod.GET, RequestMethod.POST })
    public void content(@RequestParam String workspaceId,
                        @RequestParam String viewId,
                        HttpServletResponse response) throws IOException
    {
        Map<String, Object> row = adminShareMapper.selectShareDetail(workspaceId, viewId);
        String base64 = adminShareMapper.selectShareContent(workspaceId, viewId);
        // MimeDecoder 容忍换行等空白字符，与 SQL 端的 replace 形成双保险
        byte[] data = (base64 == null || base64.isEmpty())
                ? new byte[0]
                : Base64.getMimeDecoder().decode(base64);

        String name = row == null ? "share" : String.valueOf(row.getOrDefault("publishName", "share"));
        String fileName = URLEncoder.encode(name + ".bin", StandardCharsets.UTF_8.name())
                .replaceAll("\\+", "%20");

        response.reset();
        response.setContentType("application/octet-stream");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + fileName);
        response.setContentLength(data.length);
        response.getOutputStream().write(data);
        response.getOutputStream().flush();
    }

    /** 撤回单条：链接立即失效，记录保留 */
    @PostMapping("/revoke")
    public AjaxResult revoke(@RequestParam String workspaceId, @RequestParam String viewId)
    {
        int rows = adminShareMapper.revokeShare(workspaceId, viewId);
        return rows > 0
                ? AjaxResult.success("已撤回，链接立即失效")
                : AjaxResult.error("撤回失败：记录不存在或已撤回");
    }

    /** 批量撤回 */
    @PostMapping("/batchRevoke")
    public AjaxResult batchRevoke(@RequestBody List<Map<String, String>> items)
    {
        if (items == null || items.isEmpty())
        {
            return AjaxResult.error("请先选择要撤回的分享");
        }
        int rows = adminShareMapper.batchRevokeShare(items);
        return AjaxResult.success("已撤回 " + rows + " 条分享");
    }

    /** 新建分享 */
    @PostMapping("/create")
    public AjaxResult create(@RequestParam String workspaceId,
                             @RequestParam String publishName,
                             @RequestParam Long publishedBy)
    {
        String name = publishName == null ? "" : publishName.trim();
        if (name.isEmpty())
        {
            return AjaxResult.error("请填写文档名称");
        }
        try
        {
            String viewId = adminShareMapper.createShare(workspaceId, name, publishedBy);
            return AjaxResult.success("分享已创建，链接已生成").put("viewId", viewId);
        }
        catch (DuplicateKeyException e)
        {
            return AjaxResult.error("该工作区下已存在同名分享：" + name);
        }
    }

    /* ------------------------------ 撤回记录 ------------------------------ */

    @GetMapping("/revocations")
    public TableDataInfo revocations()
    {
        startPage();
        List<Map<String, Object>> rows = adminShareMapper.selectRevocationList();
        return getDataTable(rows);
    }

    @GetMapping("/revokeStats")
    public AjaxResult revokeStats()
    {
        return AjaxResult.success(adminShareMapper.selectRevokeStats());
    }

    /* ------------------------------ 下拉选项 ------------------------------ */

    @GetMapping("/options")
    public AjaxResult options()
    {
        AjaxResult ajax = AjaxResult.success();
        ajax.put("workspaces", adminShareMapper.selectWorkspaceOptions());
        ajax.put("users", adminShareMapper.selectUserOptions());
        return ajax;
    }
}
