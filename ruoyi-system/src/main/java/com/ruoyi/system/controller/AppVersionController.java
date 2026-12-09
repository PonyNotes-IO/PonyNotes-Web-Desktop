package com.ruoyi.system.controller;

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
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.AppVersion;
import com.ruoyi.system.service.IAppVersionService;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.common.core.page.TableDataInfo;

/**
 * App版本管理Controller
 * 
 * @author 张继科
 * @date 2026-01-25
 */
@RestController
@RequestMapping({"/xmbj/appVersion", "/api/ponynotes/appVersion"})
public class AppVersionController extends BaseController
{
    /** 允许的系统类型，与字典 sys_app_type 保持一致 */
    private static final List<String> SYSTEM_TYPES = java.util.Arrays.asList("android", "ios", "web");

    /** 允许的版本类型，与字典 sys_app_version 保持一致：1-正式 2-测试 3-灰度 */
    private static final List<String> VERSION_TYPES = java.util.Arrays.asList("1", "2", "3");

    @Autowired
    private IAppVersionService appVersionService;

    /**
     * 查询App版本管理列表
     */
    @PreAuthorize("@ss.hasPermi('xmbj:appVersion:list')")
    @GetMapping("/list")
    public TableDataInfo list(AppVersion appVersion)
    {
        startPage();
        List<AppVersion> list = appVersionService.selectAppVersionList(appVersion);
        return getDataTable(list);
    }

    /**
     * 导出App版本管理列表
     */
    @PreAuthorize("@ss.hasPermi('xmbj:appVersion:export')")
    @Log(title = "App版本管理", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, AppVersion appVersion)
    {
        List<AppVersion> list = appVersionService.selectAppVersionList(appVersion);
        ExcelUtil<AppVersion> util = new ExcelUtil<AppVersion>(AppVersion.class);
        util.exportExcel(response, list, "App版本管理数据");
    }

    /**
     * 获取App版本管理详细信息
     */
    @PreAuthorize("@ss.hasPermi('xmbj:appVersion:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") String id)
    {
        AppVersion data = appVersionService.selectAppVersionById(parseId(id));
        if (data == null)
        {
            throw new ServiceException("版本记录不存在或已被删除");
        }
        return success(data);
    }

    /**
     * 新增App版本管理
     */
    @PreAuthorize("@ss.hasPermi('xmbj:appVersion:add')")
    @Log(title = "App版本管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody AppVersion appVersion)
    {
        validate(appVersion);
        checkDuplicate(appVersion);
        LoginUser loginUser = SecurityUtils.getLoginUser();
        appVersion.setOperator(String.valueOf(loginUser.getUserId()));
        appVersion.setCreatedTime(new Date());
        appVersion.setDelFlag(0);
        return toAjax(appVersionService.insertAppVersion(appVersion));
    }

    /**
     * 修改App版本管理
     */
    @PreAuthorize("@ss.hasPermi('xmbj:appVersion:edit')")
    @Log(title = "App版本管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody AppVersion appVersion)
    {
        if (appVersion.getId() == null)
        {
            throw new ServiceException("缺少版本记录 ID");
        }
        if (appVersionService.selectAppVersionById(appVersion.getId()) == null)
        {
            throw new ServiceException("版本记录不存在或已被删除");
        }
        validate(appVersion);
        checkDuplicate(appVersion);
        LoginUser loginUser = SecurityUtils.getLoginUser();
        // 只覆盖"最后操作人"，created_time 保持为首次录入时间
        appVersion.setOperator(String.valueOf(loginUser.getUserId()));
        return toAjax(appVersionService.updateAppVersion(appVersion));
    }

    /**
     * 删除App版本管理
     */
    @PreAuthorize("@ss.hasPermi('xmbj:appVersion:remove')")
    @Log(title = "App版本管理", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable String ids)
    {
        return toAjax(appVersionService.deleteAppVersionByIds(parseIds(ids)));
    }

    /** 字段校验：前端目前只做了非空校验，类型 / 枚举 / 链接格式都得后端兜住 */
    private void validate(AppVersion v)
    {
        if (StringUtils.isBlank(v.getVersionName()))
        {
            throw new ServiceException("版本名称不能为空");
        }
        v.setVersionName(v.getVersionName().trim());
        if (v.getVersionName().length() > 64)
        {
            throw new ServiceException("版本名称不能超过 64 个字符");
        }
        if (StringUtils.isBlank(v.getVersionType()) || !VERSION_TYPES.contains(v.getVersionType()))
        {
            throw new ServiceException("版本类型不合法，只能是 1-正式版本、2-测试版本、3-灰度版本");
        }
        if (v.getVersionCode() == null || v.getVersionCode() <= 0)
        {
            throw new ServiceException("版本号必须是大于 0 的整数（如 10213 表示 1.2.13）");
        }
        if (StringUtils.isBlank(v.getSystemType()) || !SYSTEM_TYPES.contains(v.getSystemType()))
        {
            throw new ServiceException("系统类型不合法，只能是 android、ios、web");
        }
        if (StringUtils.isBlank(v.getPackageUrl()))
        {
            throw new ServiceException("安装包地址不能为空");
        }
        String url = v.getPackageUrl().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://") && !url.startsWith("/"))
        {
            throw new ServiceException("安装包地址必须以 http:// 、https:// 或 / 开头");
        }
        if (v.getStatus() == null || v.getStatus() < 0 || v.getStatus() > 2)
        {
            throw new ServiceException("状态不合法，只能是 0-未发布、1-已发布、2-已停用");
        }
    }

    /** 同一系统下版本号不允许重复，否则 App 侧无法判断该升到哪个包 */
    private void checkDuplicate(AppVersion v)
    {
        AppVersion query = new AppVersion();
        query.setSystemType(v.getSystemType());
        query.setVersionCode(v.getVersionCode());
        List<AppVersion> same = appVersionService.selectAppVersionList(query);
        for (AppVersion it : same)
        {
            if (v.getId() != null && v.getId().equals(it.getId()))
            {
                continue;
            }
            throw new ServiceException("已存在同系统同版本号的记录（" + it.getVersionName()
                    + "，版本号 " + it.getVersionCode() + "），请勿重复录入");
        }
    }

    private Long parseId(String id)
    {
        if (id == null || !id.matches("\\d{1,19}"))
        {
            throw new ServiceException("版本记录 ID 不合法");
        }
        return Long.valueOf(id);
    }

    private Long[] parseIds(String ids)
    {
        if (StringUtils.isBlank(ids))
        {
            throw new ServiceException("请选择要删除的版本记录");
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
