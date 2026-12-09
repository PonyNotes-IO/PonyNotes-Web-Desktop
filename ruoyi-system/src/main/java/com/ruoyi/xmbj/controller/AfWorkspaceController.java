package com.ruoyi.xmbj.controller;

import java.util.List;
import java.util.regex.Pattern;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.enums.DataSourceType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.xmbj.domain.AfWorkspace;
import com.ruoyi.xmbj.domain.vo.AfWorkspaceVo;
import com.ruoyi.xmbj.service.IAfWorkspaceService;

/**
 * 空间Controller
 *
 * 只读：af_workspace 是 20+ 张 App 表的 FK 父表（全 ON DELETE CASCADE），
 * 后台没有新增/改名/删除的界面与二次确认，写接口已移除。
 *
 * 参数不用对象自动绑定：ownerUid=abc 会抛 NumberFormatException 原文，
 * workspaceId=abc 会把 PG 的 uuid 报错 + jar 路径吐给前端。统一手工校验。
 *
 * @author 张继科
 * @date 2026-01-25
 */
@RestController
@RequestMapping("/xmbj/workspace")
@DataSource(DataSourceType.SLAVE)
public class AfWorkspaceController extends BaseController
{
    private static final Pattern UUID_RE = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private static final Pattern NUM_RE = Pattern.compile("^\\d{1,19}$");

    private static final Pattern SMALL_INT_RE = Pattern.compile("^[01]$");

    /** 空间名称上限，与 App 侧输入框一致 */
    private static final int NAME_MAX = 100;

    @Autowired
    private IAfWorkspaceService afWorkspaceService;

    /**
     * 查询空间列表
     */
    @PreAuthorize("@ss.hasPermi('xmbj:workspace:list')")
    @GetMapping("/list")
    public TableDataInfo list(HttpServletRequest request)
    {
        startPage();
        List<AfWorkspace> list = afWorkspaceService.selectAfWorkspaceList(buildQuery(request));
        return getDataTable(list);
    }

    /**
     * 空间汇总（未删除口径，用于列表页 KPI）
     */
    @PreAuthorize("@ss.hasPermi('xmbj:workspace:list')")
    @GetMapping("/stats")
    public AjaxResult stats()
    {
        return success(afWorkspaceService.selectWorkspaceStats());
    }

    /**
     * 空间列表（含成员数 / 访客编辑权限数），供统计页与后续报表使用
     */
    @PreAuthorize("@ss.hasPermi('xmbj:workspace:list')")
    @GetMapping("/listDetail")
    public TableDataInfo listDetail(HttpServletRequest request)
    {
        startPage();
        List<AfWorkspaceVo> list = afWorkspaceService.selectAfWorkspaceVoList(buildQuery(request));
        return getDataTable(list);
    }

    /**
     * 导出空间列表
     */
    @PreAuthorize("@ss.hasPermi('xmbj:workspace:export')")
    @Log(title = "空间", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, HttpServletRequest request)
    {
        AfWorkspace query = buildQuery(request);
        List<AfWorkspace> list = afWorkspaceService.selectAfWorkspaceList(query);
        if (list.isEmpty())
        {
            throw new ServiceException("当前筛选条件下没有空间，无需导出");
        }
        ExcelUtil<AfWorkspace> util = new ExcelUtil<AfWorkspace>(AfWorkspace.class);
        util.exportExcel(response, list, "空间数据");
    }

    /**
     * 获取空间详情
     */
    @PreAuthorize("@ss.hasPermi('xmbj:workspace:query')")
    @GetMapping(value = "/{workspaceId}")
    public AjaxResult getInfo(@PathVariable("workspaceId") String workspaceId)
    {
        if (workspaceId == null || !UUID_RE.matcher(workspaceId).matches())
        {
            return AjaxResult.error("空间标识不合法，请刷新页面后重试");
        }
        AfWorkspace workspace = afWorkspaceService.selectAfWorkspaceByWorkspaceId(workspaceId);
        if (workspace == null)
        {
            return AjaxResult.error("空间不存在或已被删除");
        }
        return success(workspace);
    }

    /**
     * 手工解析筛选参数：不合法直接给中文提示，避免 500 里带异常类名与 SQL
     */
    private AfWorkspace buildQuery(HttpServletRequest request)
    {
        AfWorkspace query = new AfWorkspace();

        String workspaceName = trimToNull(request.getParameter("workspaceName"));
        if (workspaceName != null)
        {
            if (workspaceName.length() > NAME_MAX)
            {
                throw new ServiceException("空间名称最多 " + NAME_MAX + " 个字符");
            }
            query.setWorkspaceName(workspaceName);
        }

        String ownerUid = trimToNull(request.getParameter("ownerUid"));
        if (ownerUid != null)
        {
            if (!NUM_RE.matcher(ownerUid).matches())
            {
                throw new ServiceException("所有者 UID 只能填数字（App 用户 ID）");
            }
            query.setOwnerUid(Long.valueOf(ownerUid));
        }

        String workspaceType = trimToNull(request.getParameter("workspaceType"));
        if (workspaceType != null)
        {
            if (!SMALL_INT_RE.matcher(workspaceType).matches())
            {
                throw new ServiceException("空间类型只能是 0（个人）或 1（团队）");
            }
            query.setWorkspaceType(Integer.valueOf(workspaceType));
        }

        String isInitialized = trimToNull(request.getParameter("isInitialized"));
        if (isInitialized != null)
        {
            if (!SMALL_INT_RE.matcher(isInitialized).matches())
            {
                throw new ServiceException("初始化状态只能是 0（未初始化）或 1（已初始化）");
            }
            query.setIsInitialized(Integer.valueOf(isInitialized));
        }

        String memberScope = trimToNull(request.getParameter("memberScope"));
        if (memberScope != null)
        {
            if (!"multi".equals(memberScope) && !"single".equals(memberScope))
            {
                throw new ServiceException("成员规模只能是「多人协作」或「仅一人」");
            }
            query.setMemberScope(memberScope);
        }

        // 已被其它页面用到、但目前前端不传：仍做校验，避免被直接调用时把 PG 报错带出去
        String databaseStorageId = trimToNull(request.getParameter("databaseStorageId"));
        if (databaseStorageId != null)
        {
            if (!UUID_RE.matcher(databaseStorageId).matches())
            {
                throw new ServiceException("存储标识不合法，请刷新页面后重试");
            }
            query.setDatabaseStorageId(databaseStorageId);
        }

        String defaultPublishedViewId = trimToNull(request.getParameter("defaultPublishedViewId"));
        if (defaultPublishedViewId != null)
        {
            if (!UUID_RE.matcher(defaultPublishedViewId).matches())
            {
                throw new ServiceException("发布视图标识不合法，请刷新页面后重试");
            }
            query.setDefaultPublishedViewId(defaultPublishedViewId);
        }

        return query;
    }

    private static String trimToNull(String value)
    {
        if (value == null)
        {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
