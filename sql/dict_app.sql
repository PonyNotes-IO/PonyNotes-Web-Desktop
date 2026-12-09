-- App 相关字典（合并版，幂等：可重复执行，不会产生重复项）
--
-- 背景：原来有三个脚本各自往 sys_app_status 插一套数据
--      （app_version_status_dict.sql / dict_app_type_and_status.sql / dict_app_version_and_status.sql），
--      而且都是裸 insert、其中一个还写死了主键（dict_id=100、dict_code=1000~1002），
--      重复执行就在 sys_app_status 下攒出两套「未发布 / 已发布 / 已停用」，
--      App 版本管理页的状态下拉直接显示 6 个选项。
--      现在合并成一个脚本，并且每条都做「不存在才插入」的幂等判断。

-- ---------- sys_app_type：iOS / Android / Web ----------
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT 'App类型', 'sys_app_type', '0', 'admin', sysdate(), 'App类型列表'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_app_type');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_by, create_time, remark)
SELECT 1, 'iOS', 'ios', 'sys_app_type', '0', 'admin', sysdate(), 'App类型'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_type' AND dict_value = 'ios');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_by, create_time, remark)
SELECT 2, 'Android', 'android', 'sys_app_type', '0', 'admin', sysdate(), 'App类型'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_type' AND dict_value = 'android');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_by, create_time, remark)
SELECT 3, 'Web', 'web', 'sys_app_type', '0', 'admin', sysdate(), 'App类型'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_type' AND dict_value = 'web');

-- ---------- sys_app_status：未发布 / 已发布 / 已停用 ----------
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT 'App状态', 'sys_app_status', '0', 'admin', sysdate(), 'App状态列表'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_app_status');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, status, create_by, create_time, remark)
SELECT 1, '未发布', '0', 'sys_app_status', 'info', '0', 'admin', sysdate(), 'App状态'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_status' AND dict_value = '0');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, status, create_by, create_time, remark)
SELECT 2, '已发布', '1', 'sys_app_status', 'success', '0', 'admin', sysdate(), 'App状态'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_status' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, status, create_by, create_time, remark)
SELECT 3, '已停用', '2', 'sys_app_status', 'danger', '0', 'admin', sysdate(), 'App状态'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_status' AND dict_value = '2');

-- ---------- sys_app_version：正式 / 测试 / 灰度 ----------
INSERT INTO sys_dict_type (dict_name, dict_type, status, create_by, create_time, remark)
SELECT 'App版本类型', 'sys_app_version', '0', 'admin', sysdate(), 'App版本类型列表'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE dict_type = 'sys_app_version');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_by, create_time, remark)
SELECT 1, '正式版本', '1', 'sys_app_version', '0', 'admin', sysdate(), 'App版本类型'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_version' AND dict_value = '1');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_by, create_time, remark)
SELECT 2, '测试版本', '2', 'sys_app_version', '0', 'admin', sysdate(), 'App版本类型'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_version' AND dict_value = '2');

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, status, create_by, create_time, remark)
SELECT 3, '灰度版本', '3', 'sys_app_version', '0', 'admin', sysdate(), 'App版本类型'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_data WHERE dict_type = 'sys_app_version' AND dict_value = '3');
