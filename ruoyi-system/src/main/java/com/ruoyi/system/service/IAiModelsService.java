package com.ruoyi.system.service;

import java.util.List;
import com.ruoyi.system.domain.AiModels;

/**
 * AI模型管理Service接口
 * 
 * @author ruoyi
 * @date 2026-01-25
 */
public interface IAiModelsService 
{
    /**
     * 查询AI模型管理
     * 
     * @param id AI模型管理主键
     * @return AI模型管理
     */
    public AiModels selectAiModelsById(Long id);

    /**
     * 查询AI模型管理列表
     * 
     * @param aiModels AI模型管理
     * @return AI模型管理集合
     */
    public List<AiModels> selectAiModelsList(AiModels aiModels);

    /**
     * 统计同「模型名称 + 版本」的记录数
     *
     * @param name 模型名称
     * @param version 版本
     * @param excludeId 编辑时排除自身
     * @return 命中条数
     */
    public int countByNameAndVersion(String name, String version, Long excludeId);

    /**
     * 新增AI模型管理
     * 
     * @param aiModels AI模型管理
     * @return 结果
     */
    public int insertAiModels(AiModels aiModels);

    /**
     * 修改AI模型管理
     * 
     * @param aiModels AI模型管理
     * @return 结果
     */
    public int updateAiModels(AiModels aiModels);

    /**
     * 批量删除AI模型管理
     * 
     * @param ids 需要删除的AI模型管理主键集合
     * @return 结果
     */
    public int deleteAiModelsByIds(Long[] ids);

    /**
     * 删除AI模型管理信息
     * 
     * @param id AI模型管理主键
     * @return 结果
     */
    public int deleteAiModelsById(Long id);
}
