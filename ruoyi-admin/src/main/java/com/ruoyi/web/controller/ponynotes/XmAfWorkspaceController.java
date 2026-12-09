package com.ruoyi.web.controller.ponynotes;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.xmbj.domain.AfUserWorkspace;
import com.ruoyi.xmbj.domain.AfWorkspace;
import com.ruoyi.xmbj.domain.NoteBook;
import com.ruoyi.xmbj.service.AfWorkspaceService;
import org.apache.poi.sl.usermodel.Notes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ponynotes/afworkspaces")
public class XmAfWorkspaceController extends BaseController {
    @Autowired
    private AfWorkspaceService afWorkspaceService;



    /**
     * 查询工作区列表
     */
    @PreAuthorize("@ss.hasPermi('system:workspace:userworkspacelist')")
    @GetMapping("/userworkspacelist")
    public TableDataInfo userworkspacelist(AfUserWorkspace afUserWorkspace) {
        startPage();
        List<AfUserWorkspace> list = afWorkspaceService.selectAfUserWorkspaceList(afUserWorkspace);
        return getDataTable(list);
    }

    /**
     * 查询工作区列表
     */
    @PreAuthorize("@ss.hasPermi('system:workspace:list')")
    @GetMapping("/list")
    public TableDataInfo list(AfWorkspace afWorkspace) {
        startPage();
        List<AfWorkspace> list = afWorkspaceService.selectAfWorkspaceList(afWorkspace);
        return getDataTable(list);
    }

    /**
     * 导出工作区列表
     */
    @PreAuthorize("@ss.hasPermi('system:workspace:export')")
    @Log(title = "空间", businessType = BusinessType.EXPORT)
    @GetMapping("/export")
    public AjaxResult export(AfWorkspace afWorkspace) {
        List<AfWorkspace> list = afWorkspaceService.selectAfWorkspaceList(afWorkspace);
        ExcelUtil<AfWorkspace> util = new ExcelUtil<AfWorkspace>(AfWorkspace.class);
        return util.exportExcel(list, "空间数据");
    }

    /**
     * 获取工作区详细信息
     *
     * 说明：本控制器是早期的重复入口（权限点是 system:workspace:*），
     * 侧栏「空间」走的是 /xmbj/workspace/*，这里只保留读取。
     * 新增 / 修改 / 删除已移除：af_workspace 是 20+ 张 App 表的 FK 父表
     * （全 ON DELETE CASCADE），一条 delete 会连带清掉该空间的文档与成员。
     */
    @PreAuthorize("@ss.hasPermi('system:workspace:query')")
    @GetMapping(value = "/{workspaceId}")
    public AjaxResult getInfo(@PathVariable("workspaceId") String workspaceId) {
        if (!workspaceId.matches("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")) {
            return AjaxResult.error("空间标识不合法，请刷新页面后重试");
        }
        return success(afWorkspaceService.selectAfWorkspaceByWorkspaceId(workspaceId));
    }

    /**
     * 通过空间ID获取笔记
     */
    /**
     * 获取工作区详细信息
     */
    @PreAuthorize("@ss.hasPermi('system:workspace:notes')")
    @GetMapping(value = "/getnotes/{workspaceId}/{uid}")
    public TableDataInfo getNotesByWorkspaceId(@PathVariable("workspaceId") String workspaceId,@PathVariable("uid") String uid) {
        startPage();
        List<NoteBook> list = afWorkspaceService.getNotesByWorkspaceId(workspaceId,uid);
        return getDataTable(list);
    }

    /**
     * 获取工作区详细信息
     */
    @GetMapping(value = "/getnotes/{oid}")
    public AjaxResult getNotesByNoteId(@PathVariable("oid") String oid) {
        if(StringUtils.isEmpty(oid)){
            return  AjaxResult.error("notebook id 为空");
        }
        NoteBook noteBook = afWorkspaceService.getNotesByNoteId(oid);
        return AjaxResult.success(noteBook);
    }

}
