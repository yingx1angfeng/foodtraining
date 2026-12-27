# 食练手记

食练手记把日常记餐、力量训练和体重记录连起来。Android 应用负责录入和回顾，电脑上的 Python 工具从 JSON 备份生成可保存的统计和报告。只有电脑也能用仓库内的模拟数据完成全流程。

## 功能

- Android 可手动整理餐食与自定义食物，记录训练组，查看饮食、训练和体重趋势，并导入或导出备份。
- Python 分析器汇总确认餐食，区分已记录饮食日和手工标记的完整日，计算完整日营养均值及其与当前目标的比例。
- 训练统计包含次数、组数、时长和外加负重容量。体重统计使用备份内实际记录的首、末次测量。
- HTML 报告可离线打开，CSV 可交给电子表格。JSON 摘要适合进一步处理。

## 用示例数据运行

装好 [uv](https://docs.astral.sh/uv/getting-started/installation/) 后，在仓库根目录执行。Python 最低版本为 3.11，CI 使用 3.13。

```bash
uv sync --locked --python 3.13
uv run --locked foodtraining analyze examples/demo-backup.json
uv run --locked foodtraining report examples/demo-backup.json --days 7 -o demo-report.html
uv run --locked foodtraining export examples/demo-backup.json --format csv -o demo-daily.csv
```

打开 `demo-report.html`，可以看到 2 个完整饮食日、完整日平均 1090 千卡、2 次训练、496 kg 外加负重容量，以及首末次体重相差 −0.30 kg。所有示例都是合成数据。重复运行时请改用新文件名，或省略 `-o` 输出到标准输出。

可用 `--end YYYY-MM-DD` 指定窗口最后一天，默认取备份中最新的一条有效记录。若指定 `--days`，窗口包含最后一天在内的指定天数。`report` 默认 30 天，`analyze` 和 `export` 默认使用全部数据。

Windows 如果使用 Python 3.11 且项目路径包含中文，可执行 `uv sync --locked --no-editable --python 3.11`，后续命令保持同样的 `--no-editable` 参数。

安装已构建的 Wheel 时，可用 `uv tool install ./foodtraining-1.0.0-py3-none-any.whl`。在隔离环境中试用可执行 `uv tool run --isolated --from ./foodtraining-1.0.0-py3-none-any.whl foodtraining --help`。构建命令为 `uv build --no-sources`。

## Android 使用与构建

课程演示 APK 安装在独立的 `com.example.foodtraining.course` 应用空间，可与旧版共存。要迁移数据，在旧版设置中导出 JSON，再在课程版设置中选择导入。APK 最低支持 Android 8.0，Health Connect 功能需要 Android 14 及相应授权。

在 Android Studio 打开 `android/`，选择 JDK 17，安装 `platforms;android-37.0` 和 `build-tools;36.0.0`。Windows 建议在纯英文路径下打开或构建 Android 子工程，以满足 Android Gradle 插件的项目路径检查。

```bash
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Windows 用 `gradlew.bat`。APK 位于 `android/app/build/outputs/apk/debug/app-debug.apk`，通过 [Releases](https://github.com/yingx1angfeng/foodtraining/releases) 提供课程演示包。

在 App 中进入「设置 → 备份、恢复与导出」，选择「导出 JSON 备份」，再把文件交给 Python 工具。若备份来自 iOS，先通过 Android 的兼容导入合并，然后导出 Android JSON。

## 开发与测试

```bash
uv run --locked ruff check .
uv run --locked ruff format --check .
uv run --locked pytest --cov=foodtraining --cov-report=term-missing
```

测试覆盖每份、每百克与每百毫升换算，空数据、跨月窗口、无效输入、报告和 CSV。Android JVM 测试检查应用实际使用的份量换算，Android Lint 检查客户端。每次推送主分支及打开 PR 时，[GitHub Actions](https://github.com/yingx1angfeng/foodtraining/actions/workflows/verify.yml) 验证两端并构建软件包；发布标签通过检查后生成 Release。

## 隐私与数据来源

备份和报告包含个人生活记录，只在用户选择的位置读写。Python 工具离线运行，忽略照片、备注和个人资料。Android 的 AI 是可选功能，启用后会把所选文本或图片发给配置的服务。手动记餐、训练与备份流程无需密钥。仓库内的食物营养条目用于演示，请在自定义食物中使用实际包装或来源提供的数据。

Android 的早期产品构思参考了 [HealthApp](https://github.com/Lethe-wq/HealthApp)。课程版采用独立绘制的应用图标、配色和 Android 底部导航，内置食物及动作示例重新编写。原版快照、APK、签名和开发日志保留在原开发目录。详见 [版本来源](docs/history.md)、[设计与统计口径](docs/architecture.md) 和 [变更记录](CHANGELOG.md)。

项目原创源码与示例使用 [MIT 许可证](LICENSE)。Gradle Wrapper、AndroidX 和其他第三方依赖适用各自许可证。
