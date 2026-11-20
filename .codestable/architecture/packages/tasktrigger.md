# TaskTrigger

`package:tasktrigger` · `TaskTrigger/` · 独立设备任务调度应用。

- [TaskViewModel](../../../TaskTrigger/app/src/main/java/com/tasktrigger/ui/TaskViewModel.kt)提供任务编辑与日志入口；[TaskOperations](../../../TaskTrigger/app/src/main/java/com/tasktrigger/domain/TaskOperations.kt)是保存、启停、删除、手动执行、闹钟到达和开机恢复的共同编排入口。
- [AlarmTaskScheduler](../../../TaskTrigger/app/src/main/java/com/tasktrigger/domain/AlarmTaskScheduler.kt) 负责 AlarmManager 对接，[TaskAlarmReceiver](../../../TaskTrigger/app/src/main/java/com/tasktrigger/receiver/TaskAlarmReceiver.kt) 和 [BootReceiver](../../../TaskTrigger/app/src/main/java/com/tasktrigger/receiver/BootReceiver.kt) 将系统事件交给领域层。[AndroidManifest.xml](../../../TaskTrigger/app/src/main/AndroidManifest.xml)声明权限与组件。
- [TaskTriggerDatabase](../../../TaskTrigger/app/src/main/java/com/tasktrigger/data/TaskTriggerDatabase.kt) 持久化任务和执行日志，[CommandExecutor](../../../TaskTrigger/app/src/main/java/com/tasktrigger/domain/CommandExecutor.kt) 是设备命令执行边界。定时、权限与日志的语义见[定时任务](../../requirements/contexts/scheduled-task.md)。
