package com.ruoyi.web.controller.system;

import java.util.ArrayList;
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
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.system.domain.AiModels;
import com.ruoyi.system.service.IAiModelsService;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.common.core.page.TableDataInfo;

/**
 * AI模型管理Controller
 *
 * @author ruoyi
 * @date 2026-01-25
 */
@RestController
@RequestMapping({"/system/models", "/api/ponynotes/aiModelConfig"})
public class AiModelsController extends BaseController
{
    @Autowired
    private IAiModelsService aiModelsService;

    /** 脱敏占位符：前端回填的密钥含此串时视为「未修改」 */
    private static final String MASK = "****";

    /**
     * 查询AI模型管理列表
     */
    @PreAuthorize("@ss.hasPermi('system:models:list')")
    @GetMapping("/list")
    public TableDataInfo list(AiModels aiModels)
    {
        startPage();
        List<AiModels> list = aiModelsService.selectAiModelsList(aiModels);
        return getDataTable(list);
    }

    /**
     * 导出AI模型管理列表（不含密钥，见 AiModels.apiKey 上的注释）
     */
    @PreAuthorize("@ss.hasPermi('system:models:export')")
    @Log(title = "AI模型管理", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, AiModels aiModels)
    {
        List<AiModels> list = aiModelsService.selectAiModelsList(aiModels);
        ExcelUtil<AiModels> util = new ExcelUtil<AiModels>(AiModels.class);
        util.exportExcel(response, list, "AI模型管理数据");
    }

    /**
     * 获取AI模型管理详细信息
     */
    @PreAuthorize("@ss.hasPermi('system:models:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") String id)
    {
        Long pk = parseId(id);
        AiModels model = aiModelsService.selectAiModelsById(pk);
        if (model == null)
        {
            return AjaxResult.error("模型不存在或已被删除");
        }
        return success(model);
    }

    /**
     * 新增AI模型管理
     */
    @PreAuthorize("@ss.hasPermi('system:models:add')")
    @Log(title = "AI模型管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody AiModels aiModels)
    {
        validate(aiModels, true);
        if (aiModelsService.countByNameAndVersion(aiModels.getName().trim(),
                trimToNull(aiModels.getVersion()), null) > 0)
        {
            throw new ServiceException("已存在同名同版本的模型，请修改模型名称或版本");
        }
        aiModels.setName(aiModels.getName().trim());
        aiModels.setVersion(trimToNull(aiModels.getVersion()));
        aiModels.setCreatedAt(new java.util.Date());
        aiModels.setOperator(String.valueOf(getUserId()));
        return toAjax(aiModelsService.insertAiModels(aiModels));
    }

    /**
     * 修改AI模型管理
     */
    @PreAuthorize("@ss.hasPermi('system:models:edit')")
    @Log(title = "AI模型管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody AiModels aiModels)
    {
        if (aiModels.getId() == null)
        {
            throw new ServiceException("缺少模型 ID");
        }
        if (aiModelsService.selectAiModelsById(aiModels.getId()) == null)
        {
            throw new ServiceException("模型不存在或已被删除");
        }
        validate(aiModels, false);
        if (aiModelsService.countByNameAndVersion(aiModels.getName().trim(),
                trimToNull(aiModels.getVersion()), aiModels.getId()) > 0)
        {
            throw new ServiceException("已存在同名同版本的模型，请修改模型名称或版本");
        }
        aiModels.setName(aiModels.getName().trim());
        aiModels.setVersion(trimToNull(aiModels.getVersion()));
        // 密钥留空（或回传脱敏值）表示不修改，避免把 **** 写进库里覆盖真实密钥
        if (aiModels.getApiKey() == null || aiModels.getApiKey().trim().isEmpty()
                || aiModels.getApiKey().contains(MASK))
        {
            aiModels.setApiKey(null);
        }
        aiModels.setOperator(String.valueOf(getUserId()));
        return toAjax(aiModelsService.updateAiModels(aiModels));
    }

    /**
     * 删除AI模型管理
     */
    @PreAuthorize("@ss.hasPermi('system:models:remove')")
    @Log(title = "AI模型管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable String[] ids)
    {
        List<Long> pkList = new ArrayList<>();
        for (String raw : ids)
        {
            pkList.add(parseId(raw));
        }
        for (Long pk : pkList)
        {
            if (aiModelsService.selectAiModelsById(pk) == null)
            {
                return AjaxResult.error("模型不存在或已被删除");
            }
        }
        return toAjax(aiModelsService.deleteAiModelsByIds(pkList.toArray(new Long[0])));
    }

    /** 路径参数校验：id 走字符串接收，避免非法值回显 'java.lang.Long' 这类内部类型描述符 */
    private Long parseId(String raw)
    {
        if (raw == null || !raw.trim().matches("\\d{1,19}"))
        {
            throw new ServiceException("模型 ID 不合法");
        }
        return Long.valueOf(raw.trim());
    }

    private String trimToNull(String value)
    {
        if (value == null)
        {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 字段校验：表上 name 是 NOT NULL、各列有长度上限，全部靠前端挡的话，
     * 直接调接口就能写进超长值或空名称。
     */
    private void validate(AiModels model, boolean isAdd)
    {
        String name = trimToNull(model.getName());
        if (name == null)
        {
            throw new ServiceException("模型名称不能为空");
        }
        if (name.length() > 100)
        {
            throw new ServiceException("模型名称不能超过 100 个字符");
        }
        String version = trimToNull(model.getVersion());
        if (version != null && version.length() > 50)
        {
            throw new ServiceException("版本不能超过 50 个字符");
        }
        String apiKey = trimToNull(model.getApiKey());
        if (isAdd && apiKey == null)
        {
            throw new ServiceException("API 密钥不能为空");
        }
        if (apiKey != null && !apiKey.contains(MASK) && apiKey.length() > 500)
        {
            throw new ServiceException("API 密钥不能超过 500 个字符");
        }
        String apiUrl = trimToNull(model.getApiUrl());
        if (apiUrl == null)
        {
            throw new ServiceException("API 调用地址不能为空");
        }
        if (apiUrl.length() > 500)
        {
            throw new ServiceException("API 调用地址不能超过 500 个字符");
        }
        if (!apiUrl.matches("(?i)^(https?)://.+"))
        {
            throw new ServiceException("API 调用地址必须以 http:// 或 https:// 开头");
        }
        Integer status = model.getStatus();
        if (status == null)
        {
            model.setStatus(0);
        }
        else if (status != 0 && status != 1 && status != 2)
        {
            throw new ServiceException("状态只能为 0（未发布）、1（启用）或 2（停用）");
        }
    }
}
