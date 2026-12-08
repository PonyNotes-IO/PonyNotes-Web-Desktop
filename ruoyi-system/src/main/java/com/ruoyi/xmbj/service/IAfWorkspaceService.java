package com.ruoyi.xmbj.service;

import java.util.List;
import com.ruoyi.xmbj.domain.AfWorkspace;
import com.ruoyi.xmbj.domain.vo.AfWorkspaceVo;

public interface IAfWorkspaceService 
{
    public AfWorkspace selectAfWorkspaceByWorkspaceId(String workspaceId);

    public List<AfWorkspace> selectAfWorkspaceList(AfWorkspace afWorkspace);

    public List<AfWorkspaceVo> selectAfWorkspaceVoList(AfWorkspace afWorkspace);

    public int insertAfWorkspace(AfWorkspace afWorkspace);

    public int updateAfWorkspace(AfWorkspace afWorkspace);

    public int deleteAfWorkspaceByWorkspaceIds(String[] workspaceIds);

    public int deleteAfWorkspaceByWorkspaceId(String workspaceId);

    /**
     * 空间汇总（整表口径）：总数、个人空间、团队空间、已初始化、已删除
     *
     * @return 汇总结果
     */
    public java.util.Map<String, Object> selectWorkspaceStats();
}
