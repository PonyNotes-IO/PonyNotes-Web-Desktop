package com.ruoyi.system.controller;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.DownloadLink;
import com.ruoyi.system.service.IDownloadLinkService;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.common.core.page.TableDataInfo;

/**
 * 下载链接配置Controller
 * 用于后台管理 xmbj-www-ui /download 页面各平台的下载链接
 *
 * @author 张继科
 * @date 2026-08-05
 */
@RestController
@RequestMapping("/xmbj/downloadLink")
public class DownloadLinkController extends BaseController
{
    /** 允许的平台，必须与官网 download.vue 的 platforms 常量一致，否则官网匹配不到链接 */
    private static final List<String> PLATFORMS = Arrays.asList("Windows", "macOS", "Android/Pad", "iPhone/iPad");

    @Autowired
    private IDownloadLinkService downloadLinkService;

    /**
     * 查询下载链接列表
     */
    @PreAuthorize("@ss.hasPermi('xmbj:downloadLink:list')")
    @GetMapping("/list")
    public TableDataInfo list(DownloadLink downloadLink)
    {
        startPage();
        List<DownloadLink> list = downloadLinkService.selectDownloadLinkList(downloadLink);
        return getDataTable(list);
    }

    /**
     * 公开接口：查询已启用的下载链接列表（供 xmbj-www-ui /download 页面调用，无需登录）
     */
    @Anonymous
    @GetMapping("/public/list")
    public AjaxResult publicList()
    {
        DownloadLink query = new DownloadLink();
        query.setStatus(1);
        List<DownloadLink> list = downloadLinkService.selectDownloadLinkList(query);
        // 公开接口只暴露官网渲染需要的字段，不要把 operation / del_flag / 备注带出去
        List<java.util.Map<String, Object>> data = new java.util.ArrayList<>();
        for (DownloadLink it : list)
        {
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("id", it.getId());
            row.put("platform", it.getPlatform());
            row.put("archLabel", it.getArchLabel());
            row.put("archDesc", it.getArchDesc());
            row.put("version", it.getVersion());
            row.put("downloadUrl", it.getDownloadUrl());
            row.put("sortOrder", it.getSortOrder());
            data.add(row);
        }
        return AjaxResult.success(data);
    }

    /**
     * 导出下载链接列表
     */
    @PreAuthorize("@ss.hasPermi('xmbj:downloadLink:export')")
    @Log(title = "下载链接配置", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, DownloadLink downloadLink)
    {
        List<DownloadLink> list = downloadLinkService.selectDownloadLinkList(downloadLink);
        ExcelUtil<DownloadLink> util = new ExcelUtil<DownloadLink>(DownloadLink.class);
        util.exportExcel(response, list, "下载链接配置数据");
    }

    /**
     * 获取下载链接详细信息
     */
    @PreAuthorize("@ss.hasPermi('xmbj:downloadLink:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") String id)
    {
        DownloadLink data = downloadLinkService.selectDownloadLinkById(parseId(id));
        if (data == null)
        {
            throw new ServiceException("下载链接不存在或已被删除");
        }
        return success(data);
    }

    /**
     * 新增下载链接
     */
    @PreAuthorize("@ss.hasPermi('xmbj:downloadLink:add')")
    @Log(title = "下载链接配置", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody DownloadLink downloadLink)
    {
        validate(downloadLink);
        checkDuplicate(downloadLink);
        LoginUser loginUser = SecurityUtils.getLoginUser();
        downloadLink.setOperator(String.valueOf(loginUser.getUserId()));
        downloadLink.setCreatedTime(new Date());
        downloadLink.setDelFlag(0);
        if (downloadLink.getSortOrder() == null) {
            downloadLink.setSortOrder(0);
        }
        if (downloadLink.getStatus() == null) {
            downloadLink.setStatus(1);
        }
        return toAjax(downloadLinkService.insertDownloadLink(downloadLink));
    }

    /**
     * 修改下载链接
     */
    @PreAuthorize("@ss.hasPermi('xmbj:downloadLink:edit')")
    @Log(title = "下载链接配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody DownloadLink downloadLink)
    {
        if (downloadLink.getId() == null)
        {
            throw new ServiceException("缺少下载链接 ID");
        }
        if (downloadLinkService.selectDownloadLinkById(downloadLink.getId()) == null)
        {
            throw new ServiceException("下载链接不存在或已被删除");
        }
        validate(downloadLink);
        checkDuplicate(downloadLink);
        LoginUser loginUser = SecurityUtils.getLoginUser();
        downloadLink.setOperator(String.valueOf(loginUser.getUserId()));
        return toAjax(downloadLinkService.updateDownloadLink(downloadLink));
    }

    /**
     * 删除下载链接
     */
    @PreAuthorize("@ss.hasPermi('xmbj:downloadLink:remove')")
    @Log(title = "下载链接配置", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable String ids)
    {
        return toAjax(downloadLinkService.deleteDownloadLinkByIds(parseIds(ids)));
    }

    private void validate(DownloadLink d)
    {
        if (StringUtils.isBlank(d.getPlatform()) || !PLATFORMS.contains(d.getPlatform()))
        {
            throw new ServiceException("平台不合法，只能是 Windows、macOS、Android/Pad、iPhone/iPad");
        }
        if (StringUtils.isBlank(d.getDownloadUrl()))
        {
            throw new ServiceException("下载链接不能为空");
        }
        String url = d.getDownloadUrl().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://"))
        {
            throw new ServiceException("下载链接必须以 http:// 或 https:// 开头");
        }
        if (url.length() > 500)
        {
            throw new ServiceException("下载链接不能超过 500 个字符");
        }
        if (d.getArchLabel() != null && d.getArchLabel().length() > 64)
        {
            throw new ServiceException("架构标签不能超过 64 个字符");
        }
        if (d.getStatus() != null && d.getStatus() != 0 && d.getStatus() != 1)
        {
            throw new ServiceException("状态不合法，只能是 0-禁用、1-启用");
        }
    }

    /** 同一平台同一架构只保留一条启用记录，官网按平台取排序最前的一条，重复会导致跳错包 */
    private void checkDuplicate(DownloadLink d)
    {
        DownloadLink query = new DownloadLink();
        query.setPlatform(d.getPlatform());
        List<DownloadLink> same = downloadLinkService.selectDownloadLinkList(query);
        String arch = StringUtils.isBlank(d.getArchLabel()) ? "" : d.getArchLabel().trim();
        for (DownloadLink it : same)
        {
            if (d.getId() != null && d.getId().equals(it.getId()))
            {
                continue;
            }
            String existArch = StringUtils.isBlank(it.getArchLabel()) ? "" : it.getArchLabel().trim();
            if (existArch.equals(arch))
            {
                throw new ServiceException("「" + d.getPlatform() + " · " + (arch.isEmpty() ? "通用" : arch)
                        + "」的下载链接已存在，请直接编辑原记录");
            }
        }
    }

    private Long parseId(String id)
    {
        if (id == null || !id.matches("\\d{1,19}"))
        {
            throw new ServiceException("下载链接 ID 不合法");
        }
        return Long.valueOf(id);
    }

    private Long[] parseIds(String ids)
    {
        if (StringUtils.isBlank(ids))
        {
            throw new ServiceException("请选择要删除的下载链接");
        }
        String[] parts = ids.split(",");
        Long[] result = new Long[parts.length];
        for (int i = 0; i < parts.length; i++)
        {
            result[i] = parseId(parts[i].trim());
        }
        return result;
    }
}
