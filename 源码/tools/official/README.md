# Minecraft 26.1 至 26.2 构建

在源码目录运行 `python3 tools/official/build.py`，使用 Java 25 分别构建 26.1、26.1.1、26.1.2 和 26.2。传入单个 Minecraft 版本即可只构建该版本。

```sh
python3 tools/official/build.py 26.1.2
```

- 安装包默认写入 `dist`，文件名包含 Minecraft 版本与模组版本。用 `--mod-version` 和 `--output-dir` 调整输出。
- 三个 26.1 系列构建使用 `recovered/26.1` 的同一套 Java 源码，并分别对照对应 Minecraft 和 Fabric API 编译。26.2 使用 `recovered/26.2`。
- 脚本识别当前实例、Gradle 缓存与 Java 25。可用 `--instance`、`--gradle-home` 和 `--javac` 指定位置。缺少依赖时，从 Mojang 与 Fabric 下载并校验 SHA-1。
- 这些 Minecraft 版本使用官方命名空间，直接编译后即可供 Fabric Loader 加载。打包过程保留原版模组资源和 MPL-2.0 许可证，每个包的 Fabric 版本条件锁定对应 Minecraft 稳定版。
