-- 七牛云容量历史记录表
drop table if exists qiniu_capacity_history;
create table qiniu_capacity_history (
  history_id         bigint(20)     not null auto_increment    comment '历史记录ID',
  record_date        date            not null                   comment '记录日期',
  capacity_bytes     bigint(20)     default 0                 comment '容量（字节）',
  capacity_tb       decimal(10, 2) default 0.00           comment '容量（TB）',
  file_count        bigint(20)     default 0                 comment '文件数量',
  usage_rate        decimal(5, 2)  default 0.00           comment '使用率（%）',
  create_time       datetime                                   comment '创建时间',
  primary key (history_id),
  unique key uk_record_date (record_date)
) engine=innodb auto_increment=1 comment = '七牛云容量历史记录表';

-- 本表只由定时任务（QiniuCapacityHistoryServiceImpl）按月写入真实容量，
-- 不再内置任何示例行；空表时页面显示「暂无历史记录」。
