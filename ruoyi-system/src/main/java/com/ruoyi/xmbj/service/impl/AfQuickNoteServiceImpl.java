package com.ruoyi.xmbj.service.impl;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;
import com.ruoyi.xmbj.domain.AfQuickNote;
import com.ruoyi.xmbj.mapper.AfQuickNoteMapper;
import com.ruoyi.xmbj.service.IAfQuickNoteService;

/**
 * 快速笔记Service业务层处理
 *
 * 数据在 PG（SLAVE），且表结构是 Go 端建的：主键 quick_note_id，正文在 data(jsonb)。
 *
 * @author 张继科
 * @date 2026-01-25
 */
@Service
@DataSource(DataSourceType.SLAVE)
public class AfQuickNoteServiceImpl implements IAfQuickNoteService
{
    @Autowired
    private AfQuickNoteMapper afQuickNoteMapper;

    /**
     * 查询快速笔记
     *
     * @param id 快速笔记主键
     * @return 快速笔记
     */
    @Override
    @DataSource(DataSourceType.SLAVE)
    public AfQuickNote selectAfQuickNoteById(String id)
    {
        return afQuickNoteMapper.selectAfQuickNoteById(id);
    }

    /**
     * 查询快速笔记列表
     *
     * @param afQuickNote 快速笔记
     * @return 快速笔记
     */
    @Override
    @DataSource(DataSourceType.SLAVE)
    public List<AfQuickNote> selectAfQuickNoteList(AfQuickNote afQuickNote)
    {
        return afQuickNoteMapper.selectAfQuickNoteList(afQuickNote);
    }

    /**
     * 按同样的筛选条件统计条数
     *
     * @param afQuickNote 快速笔记
     * @return 条数
     */
    @Override
    @DataSource(DataSourceType.SLAVE)
    public long selectAfQuickNoteCount(AfQuickNote afQuickNote)
    {
        return afQuickNoteMapper.selectAfQuickNoteCount(afQuickNote);
    }
}
