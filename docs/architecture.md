# 架构与统计口径

```mermaid
flowchart LR
    A["Android Compose 日志"] --> B["应用私有 JSON"]
    B --> C["导出 ft1 JSON"]
    C --> D["Python 解析和校验"]
    D --> E["逐日归并与统计"]
    E --> F["JSON 摘要"]
    E --> G["HTML 报告"]
    E --> H["CSV"]
```

- Android 客户端在 `MainActivity` 管理入口与状态，`Today`、`Workout`、`Dashboard` 等文件负责各界面。持久化使用 `AtomicFile`；导入合并和导出由 `Backup.kt` 提供。
- `backup.py` 解析 Android `ft1` 格式，保留分析用字段并定义类型；`analysis.py` 执行日期窗口过滤和统计；`report.py` 渲染 HTML 或 CSV；`cli.py` 处理命令行和文件。
- Android 和 Python 分别使用 Gradle Wrapper 和锁定的 uv 环境。入口函数在测试中以本地文件和输出缓冲验证。Python 运行时只依赖标准库。

## 输入格式

| 字段 | 含义 |
| --- | --- |
| `v` | Android 格式标识 `ft1` |
| `meals` | 餐食列表。日期在 `d`，草稿由 `draft` 标记，份量列表在 `food` |
| `meals[].food[]` | `[名称, 单位, 千卡, 蛋白质, 碳水, 脂肪, 来源, 别名, 数量, ...]` |
| `days` | 日期到完整日标记的映射 |
| `goals` | 当前热量、蛋白质、碳水、脂肪目标 |
| `sessions` | 已完成训练，含日期 `d`、分钟 `minutes`、动作组 `moves[].sets[]` |
| `weights` | 日期到体重 kg 的映射 |

缺少可选记录集合的早期 Android 导出仍可读取。日期采用 `YYYY-MM-DD`，文件使用 UTF-8，可含 BOM。为了限制图片备份的内存消耗，CLI 接收最多 32 MiB 的 JSON。解析报错会指出字段位置。

## 统计规则

- 确认餐食参与营养合计。单位为克或毫升时以每 100 单位换算，单位为份时以每份换算。目标比例使用当前目标和完整日平均值，历史目标变动无法从该格式重建。
- 训练容量是各组重量 kg 乘重复次数之和。徒手组计入统计组数和次数，0 kg 的组给容量贡献 0。
- 趋势使用备份里已保存的测量。没有营养或体重观测的单元格留空。CSV 每行对应至少有一类记录的日期。
- Health Connect 会话中临时读取、未保存到备份的记录不会出现在 Python 分析中。项目没有验证不同设备上健康授权界面的全部路径。
