-- 字典数据去重 / 孤儿清理（维护脚本，执行前请先备份 sys_dict_data）
--
-- 用途：历史上有多个初始化脚本重复往 sys_dict_type / sys_dict_data 插数据，
--      导致同一个字典类型下出现多套同值选项（如 sys_app_status 下两套
--      「未发布 / 已发布 / 已停用」，App 版本页的下拉直接显示 6 个）。
--      新版代码已禁止同类型下重复键值、也禁止给不存在的类型加数据，
--      但历史库需要跑一次本脚本清理。

-- 1) 看一下有哪些重复（同类型 + 同键值出现多次）
SELECT dict_type, dict_value, COUNT(*) AS cnt, GROUP_CONCAT(dict_code ORDER BY dict_code) AS codes
FROM sys_dict_data
GROUP BY dict_type, dict_value
HAVING COUNT(*) > 1;

-- 2) 删掉重复项：同类型同键值只保留 dict_code 最小的那条
DELETE d FROM sys_dict_data d
JOIN (
    SELECT dict_type, dict_value, MIN(dict_code) AS keep_code
    FROM sys_dict_data
    GROUP BY dict_type, dict_value
    HAVING COUNT(*) > 1
) k ON k.dict_type = d.dict_type AND k.dict_value = d.dict_value
WHERE d.dict_code > k.keep_code;

-- 3) 清理孤儿数据：dict_type 在 sys_dict_type 里已经不存在的记录
DELETE d FROM sys_dict_data d
LEFT JOIN sys_dict_type t ON t.dict_type = d.dict_type
WHERE t.dict_id IS NULL;

-- 4) 字典类型去重（同 dict_type 只保留 dict_id 最小的那条）
DELETE t FROM sys_dict_type t
JOIN (
    SELECT dict_type, MIN(dict_id) AS keep_id
    FROM sys_dict_type
    GROUP BY dict_type
    HAVING COUNT(*) > 1
) k ON k.dict_type = t.dict_type
WHERE t.dict_id > k.keep_id;

-- 5) 复核：下面两条都应返回空
SELECT dict_type, dict_value, COUNT(*) AS cnt FROM sys_dict_data GROUP BY dict_type, dict_value HAVING COUNT(*) > 1;
SELECT d.dict_code, d.dict_type FROM sys_dict_data d LEFT JOIN sys_dict_type t ON t.dict_type = d.dict_type WHERE t.dict_id IS NULL;
