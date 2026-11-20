# 定时任务

`context:scheduled-task` · 本上下文拥有设备任务的触发时间、执行资格与执行日志语义。

- **固定时间**按选定时刻与重复日安排；**倒计时**按小时/分钟计算一次性触发时刻。两种模式互斥，复制任务只生成默认关闭的草稿，不直接落库或调度。
- **立即执行**和系统触发是不同执行来源。一次性闹钟触发由持久层事务原子领取，重复投递不可重复执行。Root 命令只有在设备存在并已获得 Root 授权时才能按 Root 执行。
- **执行日志**包含来源、阶段、状态和结构化原因（`reasonCode`），适用时附退出码、命令快照及输出；超时不丢弃已经产生的输出。日志快照记录执行时信息，不用任务编辑后的值替换。

锚点：[TaskOperations](../../../TaskTrigger/app/src/main/java/com/tasktrigger/domain/TaskOperations.kt)、[TaskDao](../../../TaskTrigger/app/src/main/java/com/tasktrigger/data/TaskDao.kt)、[ExecutionLogEntity](../../../TaskTrigger/app/src/main/java/com/tasktrigger/data/ExecutionLogEntity.kt)。
