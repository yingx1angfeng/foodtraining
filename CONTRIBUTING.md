# 参与开发

先在仓库根目录执行 `uv sync --locked --python 3.13`。修改 CLI 时运行 README 中的 Ruff 和 pytest 命令，并用 `examples/demo-backup.json` 复现用例。修改 Android 时使用 README 中的 JDK、SDK 和 Gradle Wrapper 运行单测及 Lint。

反馈问题可附命令、应用版本、预期和实际行为。请用模拟或去标识化的数据复现。相册内容、备份原件、密钥和签名文件留在本地。

提交按真实完成的变更组织。新增备份字段时写明兼容规则，并检查早期 ft1 文件仍能读取。更改版本和工作流制品名后，使用标签构建并核对 Release 下载内容。
